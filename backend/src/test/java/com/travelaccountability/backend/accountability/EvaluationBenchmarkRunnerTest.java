package com.travelaccountability.backend.accountability;

import static org.assertj.core.api.Assertions.assertThat;

import com.travelaccountability.backend.accountability.EvaluationBenchmarkRunner.Result;
import com.travelaccountability.backend.accountability.EvaluationBenchmarkRunner.Scenario;
import com.travelaccountability.backend.accountability.EvaluationBenchmarkRunner.Summary;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class EvaluationBenchmarkRunnerTest {

	private static List<Result> results;
	private static List<Summary> summaries;

	@BeforeAll
	static void runOnce() throws IOException {
		results = new EvaluationBenchmarkRunner().run();
		summaries = EvaluationBenchmarkRunner.summarize(results);
		System.out.println(EvaluationBenchmarkRunner.formatTable(summaries));
		EvaluationBenchmarkRunner.writeCsv(results, EvaluationBenchmarkRunner.DEFAULT_CSV);
		EvaluationBenchmarkRunner.writeSummaryCsv(summaries, EvaluationBenchmarkRunner.DEFAULT_SUMMARY_CSV);
	}

	private static List<Result> of(String method) {
		return results.stream().filter(r -> r.method().equals(method)).toList();
	}

	private static Summary summary(String scope, String method) {
		return summaries.stream().filter(s -> s.scope().equals(scope) && s.method().equals(method)).findFirst()
				.orElseThrow();
	}

	@Test
	void suiteHas60ScenariosInFourBalancedClasses() {
		List<Scenario> scenarios = EvaluationBenchmarkRunner.scenarios();
		assertThat(scenarios).hasSize(60);
		Map<String, Long> perClass = scenarios.stream()
				.collect(Collectors.groupingBy(Scenario::scenarioClass, Collectors.counting()));
		assertThat(perClass).containsOnlyKeys(EvaluationBenchmarkRunner.CLASSES)
				.allSatisfy((k, v) -> assertThat(v).isEqualTo(15L));
		assertThat(scenarios).extracting(Scenario::id).doesNotHaveDuplicates();
		assertThat(scenarios).filteredOn(s -> !s.groundTruthAtRisk()).extracting(Scenario::scenarioClass)
				.containsOnly(EvaluationBenchmarkRunner.NORMAL);
	}

	@Test
	void generatedScenariosSatisfyTheirConstructionRules() {
		for (Scenario s : EvaluationBenchmarkRunner.scenarios()) {
			var in = s.input();
			var pending = in.tasks().stream().filter(t -> !t.resolved()).toList();
			assertThat(pending).as(s.id()).isNotEmpty();
			if (!s.scenarioClass().equals(EvaluationBenchmarkRunner.NORMAL)) {
				// no deadline has passed yet in any at-risk class: the risk is "silent"
				assertThat(pending).as(s.id()).allMatch(t -> !t.deadline().isBefore(in.today()));
				assertThat(s.expectedCriticalIds()).as(s.id()).isNotEmpty();
			}
			assertThat(in.departure()).as(s.id()).isAfter(in.today());
		}
	}

	@Test
	void isReproducibleExceptForMeasuredLatency() {
		List<Result> again = new EvaluationBenchmarkRunner().run();
		assertThat(again).usingRecursiveComparison().ignoringFields("latencyMs").isEqualTo(results);
	}

	@Test
	void writesPerScenarioAndSummaryCsvFiles() throws IOException {
		Path detail = EvaluationBenchmarkRunner.DEFAULT_CSV;
		Path agg = EvaluationBenchmarkRunner.DEFAULT_SUMMARY_CSV;
		assertThat(detail).exists();
		assertThat(agg).exists();

		List<String> rows = Files.readAllLines(detail);
		assertThat(rows).hasSize(1 + 60 * 3);
		assertThat(rows.getFirst()).startsWith("scenario,scenario_class,method,score,");
		assertThat(rows).anyMatch(l -> l.startsWith("H01,HiddenPrerequisite,DTRR,"));

		List<String> summaryRows = Files.readAllLines(agg);
		assertThat(summaryRows).hasSize(1 + 5 * 3); // ALL + 4 classes, 3 methods each
		assertThat(summaryRows.getFirst()).startsWith("scope,method,scenarios,tp,fp,fn,tn,precision,recall,f1,");
		assertThat(summaryRows).anyMatch(l -> l.startsWith("ALL,DTRR,60,"));
		assertThat(EvaluationBenchmarkRunner.formatTable(summaries)).contains("B1-Checklist", "B2-DeadlineOnly", "DTRR",
				"CAVEATS");
	}

	@Test
	void everyRecoveryActionDtrrOffersPassesTheIndependentValidityCheck() {
		assertThat(of("DTRR")).allMatch(r -> Boolean.TRUE.equals(r.allActionsValid()));
	}

	@Test
	void deadlineOnlyBaselineIsSilentUntilADeadlinePassesWhichNeverHappensInTheSyntheticAtRiskClasses() {
		// By construction no deadline has passed at evaluation time in Hidden/Late/Budget scenarios.
		assertThat(of("B2-DeadlineOnly")).allMatch(r -> !r.predictedAtRisk());
		Summary b2 = summary("ALL", "B2-DeadlineOnly");
		assertThat(b2.tp()).isZero();
		assertThat(b2.meanLeadDays()).isEqualTo(0.0);
	}

	@Test
	void summaryCountsAreInternallyConsistent() {
		for (Summary s : summaries) {
			assertThat(s.tp() + s.fp() + s.fn() + s.tn()).as(s.scope() + "/" + s.method()).isEqualTo(s.scenarios());
		}
		assertThat(summaries).filteredOn(s -> s.scope().equals("ALL")).allMatch(s -> s.scenarios() == 60);
	}

	@Test
	void everyMethodCanBeComparedOnTheSameAtRiskLabels() {
		Predicate<Result> positives = Result::groundTruthAtRisk;
		assertThat(of("B1-Checklist").stream().filter(positives).count()).isEqualTo(45);
		assertThat(of("DTRR").stream().filter(positives).count()).isEqualTo(45);
	}
}
