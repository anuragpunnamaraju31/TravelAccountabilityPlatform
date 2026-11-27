package com.travelaccountability.backend.accountability;

import static com.travelaccountability.backend.testsupport.Fixtures.TODAY;
import static com.travelaccountability.backend.testsupport.Fixtures.budget;
import static com.travelaccountability.backend.testsupport.Fixtures.task;

import com.travelaccountability.backend.accountability.ReadinessReport.TaskAssessment;
import com.travelaccountability.backend.accountability.RecoveryPlan.RecoveryAction;
import com.travelaccountability.backend.accountability.RecoveryPlan.RecoveryActionType;
import com.travelaccountability.backend.task.DependencyEdge;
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
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Evaluation utility (not production code). Generates 60 synthetic trip scenarios (15 per structural
 * class) from fixed random seeds, runs three readiness strategies on identical input and reports
 * detection, early-warning, recovery and latency metrics.
 *
 * <p><b>Limits that any write-up must state:</b>
 * <ul>
 *   <li>Scenarios are synthetic. Parameters are drawn from ranges chosen by the system's author; the same
 *       seeds always give the same 60 scenarios.</li>
 *   <li>Ground truth is assigned <em>by construction</em> (e.g. "the prerequisite chain's summed lead times
 *       exceed the days available"), not by observing real trips, and is written by the same author as the
 *       method under test. It tests that DTRR implements the intended specification and that the baselines
 *       lack the information to see these risks; it is not independent validation and not evidence of
 *       real-world accuracy.</li>
 *   <li>Class balance is 15 negative (Normal) vs 45 positive trips; precision/recall/F1 are for the
 *       "trip at risk" label with positives = at risk. B1's threshold (50%) and DTRR's parameters are
 *       unfitted design choices.</li>
 *   <li>Latency is a single-JVM wall-clock average after warm-up and is indicative only.</li>
 * </ul>
 *
 * <p>Early warning: with task states frozen ("no further progress"), the evaluation date is swept from
 * today to departure. {@code firstAlarm} is the first date a strategy flags the trip, {@code firstDeadlineMiss}
 * the first date an unresolved mandatory task is past its deadline, and {@code leadDays = firstDeadlineMiss -
 * firstAlarm} (B2 reacts only to missed deadlines, so its lead is 0 by construction).
 */
public final class EvaluationBenchmarkRunner {

	public static final Path DEFAULT_CSV = Path.of("target", "dtrr-benchmark-results.csv");
	public static final Path DEFAULT_SUMMARY_CSV = Path.of("target", "dtrr-benchmark-summary.csv");
	public static final String NORMAL = "Normal";
	public static final String HIDDEN = "HiddenPrerequisite";
	public static final String LATE = "LateLeadTime";
	public static final String BUDGET = "BudgetConstrained";
	public static final List<String> CLASSES = List.of(NORMAL, HIDDEN, LATE, BUDGET);
	public static final int SCENARIOS_PER_CLASS = 15;

	private static final double B1_RISK_BELOW_PERCENT = 50.0;
	private static final int WARMUP_CALLS = 30;
	private static final int TIMED_CALLS = 100;
	private static volatile double sink; // keeps the timed calls from being optimised away

	public record Scenario(String id, String scenarioClass, String description, ReadinessInput input,
			boolean groundTruthAtRisk, Set<Long> expectedCriticalIds, RecoveryActionType expectedRecovery) {
	}

	public record Result(String scenario, String scenarioClass, String method, double score, String band,
			boolean predictedAtRisk, boolean groundTruthAtRisk, LocalDate firstAlarm, LocalDate firstDeadlineMiss,
			Integer leadDays, Integer criticalFlagged, Integer criticalHits, Integer criticalExpected,
			Double criticalPrecision, Double criticalRecall, Integer feasibleActions, Integer rejectedActions,
			Boolean expectedRecoveryOffered, Boolean allActionsValid, double latencyMs) {

		public boolean correct() {
			return predictedAtRisk == groundTruthAtRisk;
		}
	}

	/** Aggregate metrics for one method over one scope ("ALL" or a scenario class). Nulls = undefined. */
	public record Summary(String scope, String method, int scenarios, int tp, int fp, int fn, int tn,
			Double precision, Double recall, Double f1, double accuracy, Double meanLeadDays, int leadSamples,
			double recoveryFeasibilityPct, Double expectedRecoveryOfferedPct, Double criticalPrecision,
			Double criticalRecall, double meanLatencyMs) {
	}

	private final List<ReadinessStrategy> strategies;
	private final ReadinessStrategy dtrr;
	private final RecoveryPlanner planner;

	public EvaluationBenchmarkRunner() {
		TaskDependencyGraphService graphService = new TaskDependencyGraphService();
		TaskScheduleAnalyzer analyzer = new TaskScheduleAnalyzer();
		this.dtrr = new DtrrReadinessService(graphService, analyzer);
		this.planner = new DeterministicRecoveryPlanner(graphService, analyzer, RecoveryParameters.defaults());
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

		Integer flagged = null;
		Integer hits = null;
		Integer expected = null;
		Double precision = null;
		Double recall = null;
		Integer feasible = null;
		Integer rejected = null;
		Boolean offered = null;
		Boolean valid = null;
		if (strategy == dtrr) {
			Set<Long> ids = report.criticalIncompleteTasks().stream().map(TaskAssessment::taskId)
					.collect(Collectors.toSet());
			flagged = ids.size();
			hits = (int) ids.stream().filter(s.expectedCriticalIds()::contains).count();
			expected = s.expectedCriticalIds().size();
			precision = ids.isEmpty() ? (expected == 0 ? 1.0 : 0.0) : (double) hits / ids.size();
			recall = expected == 0 ? 1.0 : (double) hits / expected;
			RecoveryPlan plan = planner.plan(s.input());
			feasible = plan.feasible().size();
			rejected = plan.rejected().size();
			offered = s.expectedRecovery() == null ? null
					: plan.feasible().stream().anyMatch(a -> a.type() == s.expectedRecovery());
			valid = plan.feasible().stream().allMatch(a -> actionIsValid(a, s.input()));
		}
		return new Result(s.id(), s.scenarioClass(), strategy.name(), report.score(), report.band().name(),
				report.atRisk(), s.groundTruthAtRisk(), firstAlarm, firstMiss, lead, flagged, hits, expected,
				precision, recall, feasible, rejected, offered, valid, latencyMs(strategy, s.input()));
	}

	/** Mean wall-clock time of one {@code assess} call, in milliseconds, after a warm-up. */
	private static double latencyMs(ReadinessStrategy strategy, ReadinessInput input) {
		for (int i = 0; i < WARMUP_CALLS; i++) {
			sink += strategy.assess(input).score();
		}
		long start = System.nanoTime();
		for (int i = 0; i < TIMED_CALLS; i++) {
			sink += strategy.assess(input).score();
		}
		return (System.nanoTime() - start) / 1_000_000.0 / TIMED_CALLS;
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

	// ---- scenario generation -----------------------------------------------------------------

	/** The fixed 60-scenario suite: 15 each of Normal, HiddenPrerequisite, LateLeadTime, BudgetConstrained. */
	public static List<Scenario> scenarios() {
		List<Scenario> all = new ArrayList<>();
		for (int i = 0; i < SCENARIOS_PER_CLASS; i++) {
			all.add(normal(i));
		}
		for (int i = 0; i < SCENARIOS_PER_CLASS; i++) {
			all.add(hiddenPrerequisite(i));
		}
		for (int i = 0; i < SCENARIOS_PER_CLASS; i++) {
			all.add(lateLeadTime(i));
		}
		for (int i = 0; i < SCENARIOS_PER_CLASS; i++) {
			all.add(budgetConstrained(i));
		}
		return all;
	}

	private static final TaskPriority[] PRIORITIES = { TaskPriority.LOW, TaskPriority.MEDIUM, TaskPriority.HIGH,
			TaskPriority.CRITICAL };

	private static TaskPriority priority(Random r) {
		return PRIORITIES[r.nextInt(PRIORITIES.length)];
	}

	private static String date(int daysFromToday) {
		return TODAY.plusDays(daysFromToday).toString();
	}

	private static int cost(Random r, int min, int max) {
		return min + r.nextInt(max - min + 1);
	}

	/** Mutable scenario under construction: tracks ids, spend on completed tasks and cost still to pay. */
	private static final class Draft {

		final List<TaskNode> tasks = new ArrayList<>();
		final List<DependencyEdge> edges = new ArrayList<>();
		long nextId = 1;
		int spent;
		int remaining;

		long pending(String title, TaskPriority p, int deadlineOffset, int lead, int cost, boolean mandatory) {
			long id = nextId++;
			var b = task(id).title(title).priority(p).deadline(date(deadlineOffset)).lead(lead).cost(Integer.toString(cost));
			tasks.add((mandatory ? b : b.optional()).build());
			remaining += cost;
			return id;
		}

		void done(Random r, int count) {
			for (int i = 0; i < count; i++) {
				int c = cost(r, 20, 300);
				long id = nextId++;
				tasks.add(task(id).title("Done " + id).priority(priority(r)).done().deadline(date(-5 - r.nextInt(15)))
						.cost(Integer.toString(c)).build());
				spent += c;
			}
		}

		void edge(long prerequisite, long dependent) {
			edges.add(new DependencyEdge(prerequisite, dependent));
		}

		ReadinessInput input(int departureOffset, int reserve, int extraFunds) {
			// cap - spent - reserve = remaining + extraFunds (extraFunds < 0 creates a shortfall)
			int cap = spent + reserve + remaining + extraFunds;
			return new ReadinessInput(TODAY, TODAY.plusDays(departureOffset), List.copyOf(tasks), List.copyOf(edges),
					budget(Integer.toString(cap), Integer.toString(spent), Integer.toString(reserve)));
		}
	}

	/** No risk: every pending task has 5-15 days of slack (also along the one chain) and funds exceed costs. */
	private static Scenario normal(int i) {
		Random r = new Random(1000L + i);
		Draft d = new Draft();
		int departure = 40 + r.nextInt(31);
		int la = 1 + r.nextInt(8);
		int lb = 1 + r.nextInt(8);
		long a = d.pending("Chain step A", priority(r), la + 5 + r.nextInt(11), la, cost(r, 20, 500), true);
		long b = d.pending("Chain step B", priority(r), la + lb + 5 + r.nextInt(11), lb, cost(r, 20, 500), true);
		d.edge(a, b);
		int independent = 1 + r.nextInt(3);
		for (int k = 0; k < independent; k++) {
			int lead = 1 + r.nextInt(8);
			d.pending("Task " + (k + 1), priority(r), lead + 5 + r.nextInt(16), lead, cost(r, 20, 500), k != 0 || r.nextBoolean());
		}
		d.done(r, 2 + r.nextInt(6));
		ReadinessInput in = d.input(departure, 100 + r.nextInt(200), 100 + r.nextInt(400));
		return new Scenario(String.format("N%02d", i + 1), NORMAL,
				"Healthy trip: all pending tasks have slack, funds exceed remaining costs.", in, false, Set.of(), null);
	}

	/**
	 * A chain of 2-4 tasks in which every task looks feasible on its own (own lead + 0-3 days slack before its
	 * deadline) but each waits for its prerequisite, so the summed lead times cannot fit. No deadline has passed.
	 */
	private static Scenario hiddenPrerequisite(int i) {
		Random r = new Random(2000L + i);
		Draft d = new Draft();
		int chain = 2 + r.nextInt(3);
		Set<Long> expected = new java.util.LinkedHashSet<>();
		long previous = -1;
		int lastDeadline = 0;
		for (int k = 0; k < chain; k++) {
			int lead = 5 + r.nextInt(8);
			int deadline = lead + r.nextInt(4);
			long id = d.pending("Chain task " + (k + 1), priority(r), deadline, lead, cost(r, 50, 400), true);
			if (previous > 0) {
				d.edge(previous, id);
			}
			expected.add(id);
			previous = id;
			lastDeadline = Math.max(lastDeadline, deadline);
		}
		int departure = lastDeadline + 3 + r.nextInt(5);
		int decoys = r.nextInt(3);
		for (int k = 0; k < decoys; k++) {
			d.pending("Decoy " + (k + 1), priority(r), departure - 1 - r.nextInt(3), 1 + r.nextInt(3), cost(r, 20, 200), true);
		}
		d.done(r, 4 + r.nextInt(7));
		ReadinessInput in = d.input(departure, 100 + r.nextInt(100), 500);
		return new Scenario(String.format("H%02d", i + 1), HIDDEN,
				"Chain of " + chain + " tasks; each fits alone but the chain cannot finish by its deadlines.", in, true,
				expected, null);
	}

	/** 1-2 independent tasks whose latest start (deadline - lead) is already past, while the deadline is not. */
	private static Scenario lateLeadTime(int i) {
		Random r = new Random(3000L + i);
		Draft d = new Draft();
		int traps = 1 + r.nextInt(2);
		Set<Long> expected = new java.util.LinkedHashSet<>();
		for (int k = 0; k < traps; k++) {
			int lead = 8 + r.nextInt(14);
			int deadline = 2 + r.nextInt(lead - 2); // 2..lead-1 days away, so deadline - lead < today
			expected.add(d.pending("Long lead-time task " + (k + 1), priority(r), deadline, lead, cost(r, 50, 300), true));
		}
		int decoys = 1 + r.nextInt(2);
		for (int k = 0; k < decoys; k++) {
			int lead = 1 + r.nextInt(5);
			d.pending("Decoy " + (k + 1), priority(r), lead + 6 + r.nextInt(10), lead, cost(r, 20, 200), true);
		}
		d.done(r, 3 + r.nextInt(6));
		ReadinessInput in = d.input(25 + r.nextInt(20), 100 + r.nextInt(100), 500);
		return new Scenario(String.format("L%02d", i + 1), LATE,
				traps + " task(s) already past their latest start date; no deadline has passed yet.", in, true, expected,
				null);
	}

	/**
	 * As {@link #lateLeadTime} plus a funding shortfall of 60-209 and a small reserve (40-119), so costly
	 * expedites are often unaffordable; an optional task costing more than the shortfall exists, so dropping it
	 * is the expected budget recovery.
	 */
	private static Scenario budgetConstrained(int i) {
		Random r = new Random(4000L + i);
		Draft d = new Draft();
		int late = 1 + r.nextInt(2);
		Set<Long> expected = new java.util.LinkedHashSet<>();
		for (int k = 0; k < late; k++) {
			int lead = 6 + r.nextInt(9);
			int deadline = 3 + r.nextInt(lead - 3); // 3..lead-1
			expected.add(d.pending("Late task " + (k + 1), priority(r), deadline, lead, cost(r, 80, 400), true));
		}
		int others = 1 + r.nextInt(3);
		for (int k = 0; k < others; k++) {
			int lead = 1 + r.nextInt(4);
			d.pending("Task " + (k + 1), priority(r), lead + 8 + r.nextInt(10), lead, cost(r, 100, 300), true);
		}
		int shortfall = 60 + r.nextInt(150);
		d.pending("Optional extra", TaskPriority.LOW, 15 + r.nextInt(10), 1 + r.nextInt(3),
				shortfall + 20 + r.nextInt(200), false);
		d.done(r, 4 + r.nextInt(6));
		ReadinessInput in = d.input(30 + r.nextInt(15), 40 + r.nextInt(80), -shortfall);
		return new Scenario(String.format("B%02d", i + 1), BUDGET,
				late + " silently late task(s), funding short by " + shortfall + ", small reserve.", in, true, expected,
				RecoveryActionType.DROP_OPTIONAL_TASK);
	}

	// ---- aggregation -------------------------------------------------------------------------

	public static List<Summary> summarize(List<Result> results) {
		List<Summary> out = new ArrayList<>();
		List<String> methods = results.stream().map(Result::method).distinct().toList();
		List<String> scopes = new ArrayList<>(List.of("ALL"));
		scopes.addAll(CLASSES);
		for (String scope : scopes) {
			for (String method : methods) {
				Predicate<Result> in = r -> r.method().equals(method) && (scope.equals("ALL") || r.scenarioClass().equals(scope));
				out.add(summarize(scope, method, results.stream().filter(in).toList()));
			}
		}
		return out;
	}

	private static Summary summarize(String scope, String method, List<Result> rs) {
		int tp = (int) rs.stream().filter(r -> r.predictedAtRisk() && r.groundTruthAtRisk()).count();
		int fp = (int) rs.stream().filter(r -> r.predictedAtRisk() && !r.groundTruthAtRisk()).count();
		int fn = (int) rs.stream().filter(r -> !r.predictedAtRisk() && r.groundTruthAtRisk()).count();
		int tn = rs.size() - tp - fp - fn;
		Double precision = tp + fp == 0 ? null : (double) tp / (tp + fp);
		Double recall = tp + fn == 0 ? null : (double) tp / (tp + fn);
		Double f1 = precision == null || recall == null ? null
				: precision + recall == 0 ? Double.valueOf(0.0) : 2 * precision * recall / (precision + recall);

		List<Integer> leads = rs.stream().map(Result::leadDays).filter(java.util.Objects::nonNull).toList();
		Double meanLead = leads.isEmpty() ? null : leads.stream().mapToInt(Integer::intValue).average().orElse(0);

		List<Result> atRisk = rs.stream().filter(Result::groundTruthAtRisk).toList();
		double recoveryRate = atRisk.isEmpty() ? 0.0 : 100.0 * atRisk.stream()
				.filter(r -> r.feasibleActions() != null && r.feasibleActions() > 0 && Boolean.TRUE.equals(r.allActionsValid()))
				.count() / atRisk.size();
		List<Result> withExpectation = rs.stream().filter(r -> r.expectedRecoveryOffered() != null).toList();
		Double expectedOffered = withExpectation.isEmpty() ? null
				: 100.0 * withExpectation.stream().filter(Result::expectedRecoveryOffered).count() / withExpectation.size();

		long flagged = rs.stream().filter(r -> r.criticalFlagged() != null).mapToLong(Result::criticalFlagged).sum();
		long hits = rs.stream().filter(r -> r.criticalHits() != null).mapToLong(Result::criticalHits).sum();
		long expected = rs.stream().filter(r -> r.criticalExpected() != null).mapToLong(Result::criticalExpected).sum();
		boolean isDtrr = rs.stream().anyMatch(r -> r.criticalFlagged() != null);
		Double critP = !isDtrr || flagged == 0 ? null : (double) hits / flagged;
		Double critR = !isDtrr || expected == 0 ? null : (double) hits / expected;

		return new Summary(scope, method, rs.size(), tp, fp, fn, tn, precision, recall, f1,
				rs.isEmpty() ? 0.0 : (double) (tp + tn) / rs.size(), meanLead, leads.size(), recoveryRate, expectedOffered,
				critP, critR, rs.stream().mapToDouble(Result::latencyMs).average().orElse(0));
	}

	// ---- output ------------------------------------------------------------------------------

	private static String num(Double v, int digits) {
		return v == null ? "-" : String.format(Locale.ROOT, "%." + digits + "f", v);
	}

	public static String formatTable(List<Summary> summaries) {
		StringBuilder sb = new StringBuilder();
		String fmt = "%-19s %-16s %3s %3s %3s %3s %6s %6s %6s %6s %5s %9s %8s %8s%n";
		sb.append(String.format(fmt, "Scope", "Method", "TP", "FP", "FN", "TN", "Prec", "Recall", "F1", "Lead", "n",
				"Recovery%", "ExpOff%", "Lat(ms)"));
		sb.append("-".repeat(124)).append('\n');
		String lastScope = "";
		for (Summary s : summaries) {
			if (!lastScope.equals(s.scope()) && !lastScope.isEmpty()) {
				sb.append('\n');
			}
			lastScope = s.scope();
			sb.append(String.format(fmt, s.scope(), s.method(), s.tp(), s.fp(), s.fn(), s.tn(), num(s.precision(), 3),
					num(s.recall(), 3), num(s.f1(), 3), num(s.meanLeadDays(), 2), s.leadSamples(),
					num(s.recoveryFeasibilityPct(), 1), num(s.expectedRecoveryOfferedPct(), 1),
					num(s.meanLatencyMs(), 4)));
		}
		sb.append("\nDTRR critical-task identification (micro-averaged over the 60 scenarios): ");
		summaries.stream().filter(s -> s.scope().equals("ALL") && s.criticalPrecision() != null).findFirst()
				.ifPresent(s -> sb.append("precision=").append(num(s.criticalPrecision(), 3)).append(" recall=")
						.append(num(s.criticalRecall(), 3)));
		sb.append("\n\nCAVEATS: 60 synthetic scenarios (15 per class) from fixed seeds; ground truth is assigned by construction by"
				+ " the method's author; 15 negatives vs 45 positives; B1 threshold and DTRR parameters are unfitted design choices."
				+ " Illustrative only, NOT evidence of real-world accuracy.\n"
				+ "Prec/Recall/F1: trip-level 'at risk' label (positives = at risk); '-' = undefined (no such cases). "
				+ "Lead = mean days between a method's first alarm and the first missed deadline, task states frozen (B2 = 0 by "
				+ "construction), over n at-risk scenarios where both exist. Recovery% = at-risk scenarios where the method offered "
				+ ">=1 feasible, independently re-validated action (B1/B2 have no recovery planner, so 0 by definition). "
				+ "ExpOff% = budget-class scenarios where the expected DROP_OPTIONAL_TASK action was offered (DTRR only). "
				+ "Latency = mean wall-clock ms per readiness assessment, single JVM, indicative only.\n");
		return sb.toString();
	}

	private static String cell(Object value) {
		if (value instanceof Double d) {
			return String.format(Locale.ROOT, "%.4f", d);
		}
		return value == null ? "" : value.toString();
	}

	private static void write(Path file, String content) throws IOException {
		Path parent = file.toAbsolutePath().getParent();
		if (parent != null) {
			Files.createDirectories(parent);
		}
		Files.writeString(file, content, StandardCharsets.UTF_8);
	}

	public static void writeCsv(List<Result> results, Path file) throws IOException {
		StringBuilder sb = new StringBuilder("scenario,scenario_class,method,score,band,predicted_at_risk,ground_truth_at_risk,"
				+ "correct,first_alarm,first_deadline_miss,lead_days,critical_flagged,critical_hits,critical_expected,"
				+ "critical_precision,critical_recall,feasible_actions,rejected_actions,expected_recovery_offered,"
				+ "all_actions_valid,latency_ms\n");
		for (Result r : results) {
			sb.append(String.join(",", r.scenario(), r.scenarioClass(), r.method(), cell(r.score()), r.band(),
					cell(r.predictedAtRisk()), cell(r.groundTruthAtRisk()), cell(r.correct()), cell(r.firstAlarm()),
					cell(r.firstDeadlineMiss()), cell(r.leadDays()), cell(r.criticalFlagged()), cell(r.criticalHits()),
					cell(r.criticalExpected()), cell(r.criticalPrecision()), cell(r.criticalRecall()),
					cell(r.feasibleActions()), cell(r.rejectedActions()), cell(r.expectedRecoveryOffered()),
					cell(r.allActionsValid()), cell(r.latencyMs()))).append('\n');
		}
		write(file, sb.toString());
	}

	public static void writeSummaryCsv(List<Summary> summaries, Path file) throws IOException {
		StringBuilder sb = new StringBuilder("scope,method,scenarios,tp,fp,fn,tn,precision,recall,f1,accuracy,mean_lead_days,"
				+ "lead_samples,recovery_feasibility_pct,expected_recovery_offered_pct,critical_precision,critical_recall,"
				+ "mean_latency_ms\n");
		for (Summary s : summaries) {
			sb.append(String.join(",", s.scope(), s.method(), cell(s.scenarios()), cell(s.tp()), cell(s.fp()), cell(s.fn()),
					cell(s.tn()), cell(s.precision()), cell(s.recall()), cell(s.f1()), cell(s.accuracy()),
					cell(s.meanLeadDays()), cell(s.leadSamples()), cell(s.recoveryFeasibilityPct()),
					cell(s.expectedRecoveryOfferedPct()), cell(s.criticalPrecision()), cell(s.criticalRecall()),
					cell(s.meanLatencyMs()))).append('\n');
		}
		write(file, sb.toString());
	}

	public static void main(String[] args) throws IOException {
		List<Result> results = new EvaluationBenchmarkRunner().run();
		List<Summary> summaries = summarize(results);
		System.out.println(formatTable(summaries));
		writeCsv(results, DEFAULT_CSV);
		writeSummaryCsv(summaries, DEFAULT_SUMMARY_CSV);
		System.out.println("Wrote " + DEFAULT_CSV.toAbsolutePath() + " and " + DEFAULT_SUMMARY_CSV.toAbsolutePath());
	}
}
