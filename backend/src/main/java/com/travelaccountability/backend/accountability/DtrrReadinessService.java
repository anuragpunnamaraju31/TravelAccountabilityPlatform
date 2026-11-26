package com.travelaccountability.backend.accountability;

import com.travelaccountability.backend.accountability.ReadinessReport.ReadinessBand;
import com.travelaccountability.backend.accountability.ReadinessReport.ReadinessFactor;
import com.travelaccountability.backend.accountability.ReadinessReport.TaskAssessment;
import com.travelaccountability.backend.common.MoneyUtil;
import com.travelaccountability.backend.task.EffectiveTaskState;
import com.travelaccountability.backend.task.TaskDependencyGraphService;
import com.travelaccountability.backend.task.TaskGraph;
import com.travelaccountability.backend.task.TaskNode;
import com.travelaccountability.backend.task.TaskSchedule;
import com.travelaccountability.backend.task.TaskScheduleAnalyzer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Dependency-aware Trip Readiness and Recovery (DTRR) readiness strategy.
 *
 * <p>score = 100 * sum(weight_i * value_i) over four factors, each in [0, 1]:
 * <ol>
 *   <li><b>completion</b>: priority-weighted share of mandatory tasks resolved;</li>
 *   <li><b>criticalPathHealth</b>: share of critical incomplete tasks whose schedule is still feasible;</li>
 *   <li><b>leadTimeSlack</b>: mean over unresolved mandatory tasks of clamp(float / slackHorizon, 0, 1);</li>
 *   <li><b>budgetCoverage</b>: funds available for tasks (cap - spent - reserve) over the cost of all unresolved tasks.</li>
 * </ol>
 * The weighted score is then capped when a hard blocker exists (a mandatory task that can no longer
 * meet its deadline, or an unfunded shortfall) so a good average cannot hide a failing trip.
 */
@Service
public class DtrrReadinessService implements ReadinessStrategy {

	private final TaskDependencyGraphService graphService;
	private final TaskScheduleAnalyzer scheduleAnalyzer;
	private final DtrrParameters params;

	@Autowired
	public DtrrReadinessService(TaskDependencyGraphService graphService, TaskScheduleAnalyzer scheduleAnalyzer) {
		this(graphService, scheduleAnalyzer, DtrrParameters.defaults());
	}

	public DtrrReadinessService(TaskDependencyGraphService graphService, TaskScheduleAnalyzer scheduleAnalyzer,
			DtrrParameters params) {
		this.graphService = graphService;
		this.scheduleAnalyzer = scheduleAnalyzer;
		this.params = params;
	}

	@Override
	public String name() {
		return "DTRR";
	}

	@Override
	public ReadinessReport assess(ReadinessInput input) {
		TaskGraph graph = graphService.build(input.tasks(), input.edges());
		Map<Long, EffectiveTaskState> states = graphService.resolveEffectiveStatuses(graph, input.today());
		Map<Long, TaskSchedule> schedules = scheduleAnalyzer.analyze(graph, input.today(), input.departure());

		List<TaskAssessment> assessments = new ArrayList<>();
		for (long id : graph.order()) {
			TaskNode task = graph.node(id);
			TaskSchedule s = schedules.get(id);
			if (s == null) {
				continue; // resolved
			}
			assessments.add(new TaskAssessment(id, task.title(), task.mandatory(), states.get(id).status(),
					task.deadline(), s.effectiveStartDeadline(), s.earliestFinish(), s.floatDays(), s.infeasible(),
					task.deadline().isBefore(input.today()), !graph.constrainedDependents(id).isEmpty(),
					s.floatDays() <= params.criticalFloatDays()));
		}
		List<TaskAssessment> openMandatory = assessments.stream().filter(TaskAssessment::mandatory).toList();
		List<TaskAssessment> critical = openMandatory.stream()
				.filter(a -> a.blocksDownstream() || a.onCriticalPath()).toList();

		// 1. completion (priority-weighted, mandatory tasks only)
		double totalWeight = 0;
		double doneWeight = 0;
		for (TaskNode t : input.tasks()) {
			if (t.mandatory()) {
				int w = params.priorityWeights().get(t.priority());
				totalWeight += w;
				doneWeight += t.resolved() ? w : 0;
			}
		}
		double completion = totalWeight == 0 ? 1.0 : doneWeight / totalWeight;

		// 2. critical-path health
		long healthy = critical.stream().filter(a -> !a.infeasible()).count();
		double health = critical.isEmpty() ? 1.0 : (double) healthy / critical.size();

		// 3. lead-time slack
		double slack = openMandatory.isEmpty() ? 1.0
				: openMandatory.stream()
						.mapToDouble(a -> clamp01((double) a.floatDays() / params.slackHorizonDays())).average()
						.orElse(1.0);

		// 4. budget coverage
		BudgetPosition budget = input.budget();
		BigDecimal required = input.remainingTaskCost();
		BigDecimal shortfall = budget.shortfallFor(required);
		double coverage;
		if (!budget.hasCap() || required.signum() == 0) {
			coverage = 1.0;
		} else {
			BigDecimal available = budget.availableForTasks().max(BigDecimal.ZERO);
			coverage = clamp01(available.divide(required, 6, RoundingMode.HALF_UP).doubleValue());
		}

		List<ReadinessFactor> factors = List.of(
				factor("completion", params.completionWeight(), completion,
						"priority-weighted share of mandatory tasks completed or skipped"),
				factor("criticalPathHealth", params.criticalPathWeight(), health,
						healthy + " of " + critical.size() + " critical incomplete tasks still feasible"),
				factor("leadTimeSlack", params.slackWeight(), slack,
						"mean schedule float of open mandatory tasks, full credit at "
								+ params.slackHorizonDays() + "+ days"),
				factor("budgetCoverage", params.budgetWeight(), coverage,
						budget.hasCap() ? "funds for tasks " + budget.availableForTasks() + " vs required " + required
								: "no budget cap set; factor is neutral"));

		double score = factors.stream().mapToDouble(ReadinessFactor::contribution).sum();
		boolean hardBlocker = openMandatory.stream().anyMatch(TaskAssessment::infeasible);
		boolean capApplied = false;
		if (hardBlocker && score > params.infeasibleScoreCap()) {
			score = params.infeasibleScoreCap();
			capApplied = true;
		}
		if (shortfall.signum() > 0 && score > params.shortfallScoreCap()) {
			score = params.shortfallScoreCap();
			capApplied = true;
		}
		score = Math.round(score * 10.0) / 10.0;

		return new ReadinessReport(name(), score, ReadinessBand.of(score), hardBlocker || shortfall.signum() > 0,
				factors, List.copyOf(assessments), List.copyOf(critical), MoneyUtil.round(shortfall), capApplied);
	}

	private static ReadinessFactor factor(String name, double weight, double value, String explanation) {
		return new ReadinessFactor(name, weight, value, weight * value * 100.0, explanation);
	}

	private static double clamp01(double v) {
		return Math.max(0.0, Math.min(1.0, v));
	}
}
