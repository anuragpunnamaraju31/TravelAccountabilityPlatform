package com.travelaccountability.backend.accountability;

import static com.travelaccountability.backend.testsupport.Fixtures.budget;
import static com.travelaccountability.backend.testsupport.Fixtures.edge;
import static com.travelaccountability.backend.testsupport.Fixtures.input;
import static com.travelaccountability.backend.testsupport.Fixtures.task;

import com.travelaccountability.backend.accountability.RecoveryPlan.RecoveryAction;
import com.travelaccountability.backend.accountability.RecoveryPlan.RecoveryActionType;
import com.travelaccountability.backend.accountability.ReadinessReport.TaskAssessment;
import com.travelaccountability.backend.task.TaskDependencyGraphService;
import com.travelaccountability.backend.task.TaskNode;
import com.travelaccountability.backend.task.TaskPriority;
import com.travelaccountability.backend.task.TaskScheduleAnalyzer;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Evaluation utility (not production code): runs hand-constructed synthetic trip scenarios through
 * three readiness strategies on identical input and reports detection, early-warning and recovery
 * metrics.
 *
 * <p><b>Limits that any write-up must state:</b> the scenarios and their ground-truth labels are
 * written by the system's author; there are only four; B1's risk threshold and DTRR's parameters
 * are design choices, not fitted values. The numbers illustrate behaviour on these cases and are
 * NOT evidence of real-world accuracy.
 *
 * <p>Early-warning metric: with task states frozen ("no further progress"), the evaluation date is
 * swept from today to departure. {@code firstAlarm} is the first date a strategy flags the trip;
 * {@code firstDeadlineMiss} is the first date an unresolved mandatory task is past its deadline;
 * {@code leadDays = firstDeadlineMiss - firstAlarm}. B2 reacts only to missed deadlines, so its
 * lead is 0 by construction.
 */
public final class EvaluationBenchmarkRunner {

	public static final Path DEFAULT_CSV = Path.of("target", "dtrr-benchmark-results.csv");
	private static final double B1_RISK_BELOW_PERCENT = 50.0;

	public record Scenario(String id, String description, ReadinessInput input, boolean groundTruthAtRisk,
			Set<Long> expectedCriticalIds, RecoveryActionType expectedRecovery) {
	}

	public record Result(String scenario, String method, double score, String band, boolean predictedAtRisk,
			boolean groundTruthAtRisk, LocalDate firstAlarm, LocalDate firstDeadlineMiss, Integer leadDays,
			Integer criticalFlagged, Double criticalPrecision, Double criticalRecall, Integer feasibleActions,
			Integer rejectedActions, Boolean expectedRecoveryOffered, Boolean allActionsValid) {

		public boolean correct() {
			return predictedAtRisk == groundTruthAtRisk;
		}
	}

	private final List<ReadinessStrategy> strategies;
	private final ReadinessStrategy dtrr;
	private final RecoveryPlanner planner;

	public EvaluationBenchmarkRunner() {
		TaskDependencyGraphService graphService = new TaskDependencyGraphService();
		TaskScheduleAnalyzer analyzer = new TaskScheduleAnalyzer();
		this.dtrr = new DtrrReadinessService(graphService, analyzer);
		this.planner = new DeterministicRecoveryPlanner(graphService, analyzer);
		this.strategies = List.of(new ChecklistBaseline(B1_RISK_BELOW_PERCENT), new DeadlineOnlyBaseline(), dtrr);
	}

	public List<Result> run() {
		List<Result> results = new ArrayList<>();
		for (Scenario s : scenarios()) {
			for (ReadinessStrategy strategy : strategies) {
				results.add(evaluate(s, strategy));
			}
		}
		return results;
	}

	private Result evaluate(Scenario s, ReadinessStrategy strategy) {
		ReadinessReport report = strategy.assess(s.input());

		LocalDate firstMiss = null;
		LocalDate firstAlarm = null;
		Integer lead = null;
		if (s.groundTruthAtRisk()) {
			firstMiss = firstDeadlineMiss(s.input());
			firstAlarm = firstAlarm(strategy, s.input());
			if (firstMiss != null && firstAlarm != null) {
				lead = (int) ChronoUnit.DAYS.between(firstAlarm, firstMiss);
			}
		}

		boolean isDtrr = strategy == dtrr;
		Integer flagged = null;
		Double precision = null;
		Double recall = null;
		Integer feasible = null;
		Integer rejected = null;
		Boolean offered = null;
		Boolean valid = null;
		if (isDtrr) {
			Set<Long> ids = report.criticalIncompleteTasks().stream().map(TaskAssessment::taskId)
					.collect(Collectors.toSet());
			flagged = ids.size();
			long hits = ids.stream().filter(s.expectedCriticalIds()::contains).count();
			precision = ids.isEmpty() ? (s.expectedCriticalIds().isEmpty() ? 1.0 : 0.0) : (double) hits / ids.size();
			recall = s.expectedCriticalIds().isEmpty() ? 1.0 : (double) hits / s.expectedCriticalIds().size();
			RecoveryPlan plan = planner.plan(s.input());
			feasible = plan.feasible().size();
			rejected = plan.rejected().size();
			offered = s.expectedRecovery() == null ? null
					: plan.feasible().stream().anyMatch(a -> a.type() == s.expectedRecovery());
			valid = plan.feasible().stream().allMatch(a -> actionIsValid(a, s.input()));
		}
		return new Result(s.id(), strategy.name(), report.score(), report.band().name(), report.atRisk(),
				s.groundTruthAtRisk(), firstAlarm, firstMiss, lead, flagged, precision, recall, feasible, rejected,
				offered, valid);
	}

	/** Independent re-check of the two hard filters, written without the planner's own helpers. */
	private static boolean actionIsValid(RecoveryAction a, ReadinessInput in) {
		boolean withinReserve = a.reserveCost().compareTo(in.budget().reserveRemaining()) <= 0;
		boolean withinDeparture = a.newDeadline() == null || !a.newDeadline().isAfter(in.departure());
		return withinReserve && withinDeparture && a.budgetRelief().signum() >= 0;
	}

	private LocalDate firstAlarm(ReadinessStrategy strategy, ReadinessInput in) {
		for (LocalDate day = in.today(); !day.isAfter(in.departure()); day = day.plusDays(1)) {
			ReadinessInput atDay = new ReadinessInput(day, in.departure(), in.tasks(), in.edges(), in.budget());
			if (strategy.assess(atDay).atRisk()) {
				return day;
			}
		}
		return null;
	}

	private static LocalDate firstDeadlineMiss(ReadinessInput in) {
		LocalDate earliest = in.tasks().stream().filter(t -> t.mandatory() && !t.resolved())
				.map(TaskNode::deadline).min(LocalDate::compareTo).orElse(null);
		if (earliest == null) {
			return null;
		}
		LocalDate miss = earliest.plusDays(1);
		if (miss.isBefore(in.today())) {
			miss = in.today();
		}
		return miss.isAfter(in.departure()) ? null : miss;
	}

	// ---- scenarios ---------------------------------------------------------------------------

	public static List<Scenario> scenarios() {
		return List.of(normal(), hiddenPrerequisiteBottleneck(), lateLeadTimeTrap(), budgetConstrainedRecovery());
	}

	private static Scenario normal() {
		var tasks = List.of(
				task(1).title("Passport").priority(TaskPriority.HIGH).done().deadline("2026-02-10").lead(10).build(),
				task(2).title("Flights").priority(TaskPriority.HIGH).done().deadline("2026-02-20").cost("600").build(),
				task(3).title("Accommodation").done().deadline("2026-02-25").lead(3).cost("500").build(),
				task(4).title("Travel insurance").done().deadline("2026-02-28").cost("80").build(),
				task(5).title("Visa").priority(TaskPriority.CRITICAL).deadline("2026-03-18").lead(7).cost("100").build(),
				task(6).title("Pack").priority(TaskPriority.LOW).deadline("2026-04-02").build());
		return new Scenario("S1-normal", "Healthy trip with ample slack; nothing is at risk.",
				input("2026-04-05", budget("3000", "1100", "200"), tasks, edge(1, 5)), false, Set.of(), null);
	}

	private static Scenario hiddenPrerequisiteBottleneck() {
		var tasks = new ArrayList<>(List.of(
				task(1).title("Renew passport").priority(TaskPriority.HIGH).deadline("2026-03-20").lead(21).cost("120").build(),
				task(2).title("Visa application").priority(TaskPriority.CRITICAL).deadline("2026-03-22").lead(10).cost("160").build(),
				task(3).title("Book flight").deadline("2026-03-23").cost("500").build()));
		for (int i = 4; i <= 10; i++) {
			tasks.add(task(i).title("Done task " + i).done().deadline("2026-02-20").build());
		}
		return new Scenario("S2-hidden-prerequisite",
				"Passport (21d) -> visa (10d) -> flight: every deadline is in the future, yet the chain cannot fit before departure.",
				input("2026-03-25", budget("4000", "1200", "300"), tasks, edge(1, 2), edge(2, 3)), true,
				Set.of(1L, 2L, 3L), RecoveryActionType.EXPEDITE_PREREQUISITE);
	}

	private static Scenario lateLeadTimeTrap() {
		var tasks = new ArrayList<>(List.of(
				task(1).title("Vaccination course").priority(TaskPriority.HIGH).deadline("2026-03-12").lead(14).cost("100").build(),
				task(2).title("Print documents").deadline("2026-03-20").build()));
		for (int i = 3; i <= 8; i++) {
			tasks.add(task(i).title("Done task " + i).done().deadline("2026-02-20").build());
		}
		return new Scenario("S3-late-lead-time",
				"A 14-day task is due 03-12 but was not started: its effective start deadline (02-26) has already passed.",
				input("2026-03-30", budget("3000", "800", "300"), tasks), true, Set.of(1L),
				RecoveryActionType.EXPEDITE_PREREQUISITE);
	}

	private static Scenario budgetConstrainedRecovery() {
		var tasks = new ArrayList<>(List.of(
				task(1).title("Visa").priority(TaskPriority.CRITICAL).deadline("2026-03-10").lead(12).cost("80").build(),
				task(2).title("Specialist vaccination").priority(TaskPriority.HIGH).deadline("2026-03-09").lead(10).cost("400").build(),
				task(3).title("Flight").deadline("2026-03-10").cost("300").build(),
				task(4).title("Insurance").deadline("2026-03-15").cost("120").build(),
				task(5).title("Guided tour deposit").optional().deadline("2026-03-20").lead(2).cost("250").build()));
		for (int i = 6; i <= 11; i++) {
			tasks.add(task(i).title("Done task " + i).done().deadline("2026-02-20").build());
		}
		return new Scenario("S4-budget-constrained",
				"Two tasks are silently late and remaining costs exceed available funds; the reserve is small, so an expensive expedite must be rejected.",
				input("2026-03-30", budget("3000", "1900", "100"), tasks), true, Set.of(1L, 2L),
				RecoveryActionType.DROP_OPTIONAL_TASK);
	}

	// ---- output ------------------------------------------------------------------------------

	public static String formatTable(List<Result> results) {
		StringBuilder sb = new StringBuilder();
		String rowFmt = "%-24s %-16s %6s %-9s %-7s %-8s %-11s %-6s%n";
		sb.append(String.format(rowFmt, "Scenario", "Method", "Score", "Flagged", "Truth", "Correct", "FirstAlarm", "Lead"));
		sb.append("-".repeat(96)).append('\n');
		for (Result r : results) {
			sb.append(String.format(rowFmt, r.scenario(), r.method(), r.score(), r.predictedAtRisk(),
					r.groundTruthAtRisk(), r.correct() ? "yes" : "NO",
					r.firstAlarm() == null ? "-" : r.firstAlarm().toString(), r.leadDays() == null ? "-" : r.leadDays()));
		}
		sb.append("-".repeat(96)).append('\n');

		Map<String, long[]> tally = new LinkedHashMap<>();
		for (Result r : results) {
			long[] t = tally.computeIfAbsent(r.method(), k -> new long[2]);
			t[0] += r.correct() ? 1 : 0;
			t[1]++;
		}
		tally.forEach((m, t) -> sb.append(String.format("%-16s correct verdicts: %d/%d%n", m, t[0], t[1])));
		sb.append("\nDTRR critical-task identification and recovery:\n");
		for (Result r : results) {
			if (r.criticalFlagged() != null) {
				sb.append(String.format("  %-24s critical flagged=%d precision=%.2f recall=%.2f | feasible actions=%d rejected=%d"
								+ " expected recovery offered=%s all actions valid=%s%n",
						r.scenario(), r.criticalFlagged(), r.criticalPrecision(), r.criticalRecall(),
						r.feasibleActions(), r.rejectedActions(), r.expectedRecoveryOffered() == null ? "n/a"
								: r.expectedRecoveryOffered(),
						r.allActionsValid()));
			}
		}
		sb.append("\nCAVEAT: 4 hand-constructed synthetic scenarios with author-assigned ground truth. Illustrative only;"
				+ " not evidence of real-world accuracy.\n"
				+ "Lead = days between a method's first alarm and the first missed deadline, with task states frozen"
				+ " (B2 is 0 by construction). '-' = no alarm / not applicable.\n");
		return sb.toString();
	}

	public static void writeCsv(List<Result> results, Path file) throws IOException {
		Path parent = file.toAbsolutePath().getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		StringBuilder sb = new StringBuilder(
				"scenario,method,score,band,predicted_at_risk,ground_truth_at_risk,correct,first_alarm,first_deadline_miss,"
						+ "lead_days,critical_flagged,critical_precision,critical_recall,feasible_actions,rejected_actions,"
						+ "expected_recovery_offered,all_actions_valid\n");
		for (Result r : results) {
			sb.append(String.join(",", r.scenario(), r.method(), Double.toString(r.score()), r.band(),
					Boolean.toString(r.predictedAtRisk()), Boolean.toString(r.groundTruthAtRisk()),
					Boolean.toString(r.correct()), cell(r.firstAlarm()), cell(r.firstDeadlineMiss()), cell(r.leadDays()),
					cell(r.criticalFlagged()), cell(r.criticalPrecision()), cell(r.criticalRecall()),
					cell(r.feasibleActions()), cell(r.rejectedActions()), cell(r.expectedRecoveryOffered()),
					cell(r.allActionsValid()))).append('\n');
		}
		Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
	}

	private static String cell(Object value) {
		return value == null ? "" : value.toString();
	}

	public static void main(String[] args) throws IOException {
		EvaluationBenchmarkRunner runner = new EvaluationBenchmarkRunner();
		List<Result> results = runner.run();
		System.out.println(formatTable(results));
		writeCsv(results, DEFAULT_CSV);
		System.out.println("Wrote " + DEFAULT_CSV.toAbsolutePath());
	}
}
