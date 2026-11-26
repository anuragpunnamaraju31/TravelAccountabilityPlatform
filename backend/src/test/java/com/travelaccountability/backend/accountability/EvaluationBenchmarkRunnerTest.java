package com.travelaccountability.backend.accountability;

import static org.assertj.core.api.Assertions.assertThat;

import com.travelaccountability.backend.accountability.EvaluationBenchmarkRunner.Result;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class EvaluationBenchmarkRunnerTest {

	private static List<Result> forMethod(List<Result> all, String method) {
		return all.stream().filter(r -> r.method().equals(method)).toList();
	}

	@Test
	void runsAllScenariosPrintsTableAndWritesCsv() throws IOException {
		EvaluationBenchmarkRunner runner = new EvaluationBenchmarkRunner();
		List<Result> results = runner.run();

		String table = EvaluationBenchmarkRunner.formatTable(results);
		System.out.println(table);
		Path csv = EvaluationBenchmarkRunner.DEFAULT_CSV;
		EvaluationBenchmarkRunner.writeCsv(results, csv);

		assertThat(csv).exists();
		List<String> lines = Files.readAllLines(csv);
		assertThat(lines).hasSize(1 + 4 * 3); // header + 4 scenarios x 3 methods
		assertThat(lines.getFirst()).startsWith("scenario,method,score,");
		assertThat(lines).anyMatch(l -> l.startsWith("S2-hidden-prerequisite,DTRR,"));
		assertThat(table).contains("B1-Checklist", "B2-DeadlineOnly", "DTRR", "CAVEAT");
	}

	@Test
	void isReproducible() {
		assertThat(new EvaluationBenchmarkRunner().run()).isEqualTo(new EvaluationBenchmarkRunner().run());
	}

	@Test
	void dtrrAgreesWithGroundTruthAndIdentifiesTheCriticalTasks() {
		List<Result> dtrr = forMethod(new EvaluationBenchmarkRunner().run(), "DTRR");

		assertThat(dtrr).hasSize(4).allMatch(Result::correct);
		assertThat(dtrr).allMatch(r -> r.criticalRecall() == 1.0 && r.criticalPrecision() == 1.0);
		assertThat(dtrr).allMatch(r -> r.allActionsValid());
		assertThat(dtrr).filteredOn(r -> r.expectedRecoveryOffered() != null)
				.allMatch(Result::expectedRecoveryOffered);
	}

	@Test
	void deadlineOnlyBaselineCannotSeeRisksBeforeADeadlinePasses() {
		List<Result> b2 = forMethod(new EvaluationBenchmarkRunner().run(), "B2-DeadlineOnly");

		// On the three at-risk scenarios no deadline has passed yet at evaluation time, so B2 stays silent
		// by definition, and its alarm (when frozen state is swept forward) coincides with the first miss.
		assertThat(b2).filteredOn(Result::groundTruthAtRisk).allMatch(r -> !r.predictedAtRisk());
		assertThat(b2).filteredOn(Result::groundTruthAtRisk).allMatch(r -> r.leadDays() == 0);
	}

	@Test
	void dtrrWarnsEarlierThanTheFirstMissedDeadline() {
		List<Result> dtrr = forMethod(new EvaluationBenchmarkRunner().run(), "DTRR");

		assertThat(dtrr).filteredOn(Result::groundTruthAtRisk).hasSize(3)
				.allMatch(r -> r.leadDays() != null && r.leadDays() > 0);
	}

	@Test
	void budgetScenarioRejectsAnExpediteTheReserveCannotAfford() {
		Result s4 = forMethod(new EvaluationBenchmarkRunner().run(), "DTRR").stream()
				.filter(r -> r.scenario().startsWith("S4")).findFirst().orElseThrow();
		assertThat(s4.rejectedActions()).isGreaterThan(0);
		assertThat(s4.feasibleActions()).isGreaterThan(0);
	}
}
