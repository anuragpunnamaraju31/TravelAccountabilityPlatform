package com.travelaccountability.backend.accountability;

import com.travelaccountability.backend.accountability.RecoveryPlan.RecoveryAction;
import com.travelaccountability.backend.accountability.RecoveryPlan.RecoveryActionType;
import com.travelaccountability.backend.accountability.RecoveryPlan.RejectedAction;
import com.travelaccountability.backend.common.MoneyUtil;
import com.travelaccountability.backend.task.TaskDependencyGraphService;
import com.travelaccountability.backend.task.TaskGraph;
import com.travelaccountability.backend.task.TaskNode;
import com.travelaccountability.backend.task.TaskSchedule;
import com.travelaccountability.backend.task.TaskScheduleAnalyzer;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Generates recovery actions and filters them deterministically against the days left before
 * departure and the emergency reserve still available:
 * <ul>
 *   <li>EXPEDITE_PREREQUISITE: shorten an infeasible task (or one of its prerequisites). Feasible only if
 *       the surcharge fits in the reserve, the expedited task finishes before departure, and the
 *       re-computed schedule is strictly better.</li>
 *   <li>RESCHEDULE_DEPENDENT: move an infeasible dependent's deadline to its earliest possible finish.
 *       Feasible only if that date is on or before departure.</li>
 *   <li>DROP_OPTIONAL_TASK: skip an optional task that is infeasible or costs money while the budget is short.</li>
 *   <li>REALLOCATE_RESERVE_BUDGET: move reserve money to task funding when mandatory tasks are unfunded.</li>
 * </ul>
 * Each action is judged on its own against the same reserve; combining actions is left to the traveller.
 */
@Service
public class DeterministicRecoveryPlanner implements RecoveryPlanner {

	private final TaskDependencyGraphService graphService;
	private final TaskScheduleAnalyzer scheduleAnalyzer;
	private final RecoveryParameters params;

	@Autowired
	public DeterministicRecoveryPlanner(TaskDependencyGraphService graphService, TaskScheduleAnalyzer scheduleAnalyzer) {
		this(graphService, scheduleAnalyzer, RecoveryParameters.defaults());
	}

	public DeterministicRecoveryPlanner(TaskDependencyGraphService graphService, TaskScheduleAnalyzer scheduleAnalyzer,
			RecoveryParameters params) {
		this.graphService = graphService;
		this.scheduleAnalyzer = scheduleAnalyzer;
		this.params = params;
	}

	@Override
	public RecoveryPlan plan(ReadinessInput input) {
		TaskGraph graph = graphService.build(input.tasks(), input.edges());
		Map<Long, TaskSchedule> base = scheduleAnalyzer.analyze(graph, input.today(), input.departure());
		BigDecimal reserve = input.budget().reserveRemaining();
		BigDecimal shortfall = input.budget().shortfallFor(input.remainingTaskCost());
		boolean noTimeLeft = !input.today().isBefore(input.departure());

		List<RecoveryAction> feasible = new ArrayList<>();
		List<RejectedAction> rejected = new ArrayList<>();

		Set<Long> infeasible = new LinkedHashSet<>();
		for (long id : graph.order()) {
			TaskSchedule s = base.get(id);
			if (s != null && s.infeasible() && graph.node(id).mandatory()) {
				infeasible.add(id);
			}
		}

		if (!infeasible.isEmpty()) {
			planExpedites(input, graph, base, infeasible, reserve, noTimeLeft, feasible, rejected);
			planReschedules(input, graph, base, infeasible, noTimeLeft, feasible, rejected);
		}
		planDrops(graph, base, shortfall, feasible);
		planReserveReallocation(shortfall, reserve, feasible, rejected);

		feasible.sort(Comparator.comparing(RecoveryAction::type)
				.thenComparing(RecoveryAction::reserveCost)
				.thenComparing(a -> a.taskId() == null ? -1L : a.taskId()));
		return new RecoveryPlan(List.copyOf(feasible), List.copyOf(rejected));
	}

	private void planExpedites(ReadinessInput input, TaskGraph graph, Map<Long, TaskSchedule> base,
			Set<Long> infeasible, BigDecimal reserve, boolean noTimeLeft, List<RecoveryAction> feasible,
			List<RejectedAction> rejected) {
		// Candidates: each infeasible task and every unresolved mandatory ancestor feeding it.
		Set<Long> candidates = new LinkedHashSet<>();
		for (long id : graph.order()) {
			if (infeasible.contains(id) || feedsAny(graph, id, infeasible)) {
				candidates.add(id);
			}
		}
		int baseDeficit = worstFloat(base, graph);
		long baseInfeasibleCount = infeasible.size();

		for (long id : candidates) {
			TaskNode task = graph.node(id);
			RecoveryActionType type = RecoveryActionType.EXPEDITE_PREREQUISITE;
			int saved = task.estimatedLeadDays() * params.expediteLeadReductionPercent() / 100;
			if (saved < 1) {
				rejected.add(new RejectedAction(type, id, "lead time of " + task.estimatedLeadDays()
						+ " day(s) is too short to expedite"));
				continue;
			}
			BigDecimal cost = MoneyUtil.max(
					MoneyUtil.round(task.estimatedCost().multiply(BigDecimal.valueOf(params.expediteCostPercent()))
							.divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)),
					MoneyUtil.round(params.expediteMinimumFee()));
			if (cost.compareTo(reserve) > 0) {
				rejected.add(new RejectedAction(type, id, "expedite surcharge " + cost
						+ " exceeds available emergency reserve " + reserve));
				continue;
			}
			if (noTimeLeft) {
				rejected.add(new RejectedAction(type, id, "no days remain before departure " + input.departure()));
				continue;
			}
			List<TaskNode> modified = input.tasks().stream()
					.map(t -> t.id() == id ? t.withLeadDays(t.estimatedLeadDays() - saved) : t).toList();
			TaskGraph g1 = graphService.build(modified, input.edges());
			Map<Long, TaskSchedule> s1 = scheduleAnalyzer.analyze(g1, input.today(), input.departure());
			LocalDate finish = s1.get(id).earliestFinish();
			if (finish.isAfter(input.departure())) {
				rejected.add(new RejectedAction(type, id, "even expedited, the task finishes " + finish
						+ ", after departure " + input.departure()));
				continue;
			}
			long remaining = g1.order().stream()
					.filter(x -> s1.containsKey(x) && g1.node(x).mandatory() && s1.get(x).infeasible()).count();
			int newDeficit = worstFloat(s1, g1);
			if (!(remaining < baseInfeasibleCount || newDeficit > baseDeficit)) {
				rejected.add(new RejectedAction(type, id, "expediting does not improve schedule feasibility"));
				continue;
			}
			feasible.add(new RecoveryAction(type, id,
					"Expedite '" + task.title() + "' (saves " + saved + " day(s))", cost, MoneyUtil.ZERO, null, saved,
					remaining == 0));
		}
	}

	private void planReschedules(ReadinessInput input, TaskGraph graph, Map<Long, TaskSchedule> base,
			Set<Long> infeasible, boolean noTimeLeft, List<RecoveryAction> feasible, List<RejectedAction> rejected) {
		RecoveryActionType type = RecoveryActionType.RESCHEDULE_DEPENDENT;
		for (long id : infeasible) {
			if (graph.constrainingPrerequisites(id).isEmpty()) {
				continue; // not a dependent: nothing upstream to wait for
			}
			TaskNode task = graph.node(id);
			LocalDate proposed = base.get(id).earliestFinish();
			if (noTimeLeft || proposed.isAfter(input.departure())) {
				rejected.add(new RejectedAction(type, id, "earliest possible completion " + proposed
						+ " is after departure " + input.departure()));
				continue;
			}
			feasible.add(new RecoveryAction(type, id,
					"Move deadline of '" + task.title() + "' from " + task.deadline() + " to " + proposed,
					MoneyUtil.ZERO, MoneyUtil.ZERO, proposed, 0, true));
		}
	}

	private void planDrops(TaskGraph graph, Map<Long, TaskSchedule> base, BigDecimal shortfall,
			List<RecoveryAction> feasible) {
		RecoveryActionType type = RecoveryActionType.DROP_OPTIONAL_TASK;
		for (long id : graph.order()) {
			TaskNode task = graph.node(id);
			TaskSchedule s = base.get(id);
			if (task.mandatory() || s == null) {
				continue;
			}
			boolean late = s.infeasible();
			boolean costsMoney = shortfall.signum() > 0 && task.estimatedCost().signum() > 0;
			if (!late && !costsMoney) {
				continue;
			}
			BigDecimal freed = MoneyUtil.round(task.estimatedCost());
			feasible.add(new RecoveryAction(type, id, "Skip optional task '" + task.title() + "'", MoneyUtil.ZERO,
					freed, null, 0, shortfall.signum() > 0 ? freed.compareTo(shortfall) >= 0 : late));
		}
	}

	private void planReserveReallocation(BigDecimal shortfall, BigDecimal reserve, List<RecoveryAction> feasible,
			List<RejectedAction> rejected) {
		if (shortfall.signum() == 0) {
			return;
		}
		RecoveryActionType type = RecoveryActionType.REALLOCATE_RESERVE_BUDGET;
		if (reserve.signum() == 0) {
			rejected.add(new RejectedAction(type, null, "no emergency reserve available to cover shortfall " + shortfall));
			return;
		}
		BigDecimal amount = MoneyUtil.min(shortfall, reserve);
		feasible.add(new RecoveryAction(type, null,
				"Move " + amount + " from the emergency reserve to task funding (shortfall " + shortfall + ")",
				amount, amount, null, 0, amount.compareTo(shortfall) >= 0));
	}

	/** True if {@code id} is an unresolved mandatory prerequisite (transitively) of any task in {@code targets}. */
	private boolean feedsAny(TaskGraph graph, long id, Set<Long> targets) {
		TaskNode self = graph.node(id);
		if (!self.mandatory() || self.resolved()) {
			return false;
		}
		List<Long> stack = new ArrayList<>(graph.constrainedDependents(id));
		Set<Long> seen = new LinkedHashSet<>();
		while (!stack.isEmpty()) {
			long next = stack.remove(stack.size() - 1);
			if (!seen.add(next)) {
				continue;
			}
			if (targets.contains(next)) {
				return true;
			}
			stack.addAll(graph.constrainedDependents(next));
		}
		return false;
	}

	private static int worstFloat(Map<Long, TaskSchedule> schedules, TaskGraph graph) {
		return schedules.entrySet().stream()
				.filter(e -> graph.node(e.getKey()).mandatory())
				.mapToInt(e -> e.getValue().floatDays()).min().orElse(Integer.MAX_VALUE);
	}
}
