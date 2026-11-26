package com.travelaccountability.backend.accountability;

import static com.travelaccountability.backend.testsupport.Fixtures.budget;
import static com.travelaccountability.backend.testsupport.Fixtures.edge;
import static com.travelaccountability.backend.testsupport.Fixtures.input;
import static com.travelaccountability.backend.testsupport.Fixtures.noBudget;
import static com.travelaccountability.backend.testsupport.Fixtures.task;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.travelaccountability.backend.accountability.ReadinessReport.ReadinessBand;
import com.travelaccountability.backend.accountability.ReadinessReport.ReadinessFactor;
import com.travelaccountability.backend.accountability.ReadinessReport.TaskAssessment;
import com.travelaccountability.backend.task.TaskDependencyGraphService;
import com.travelaccountability.backend.task.TaskPriority;
import com.travelaccountability.backend.task.TaskScheduleAnalyzer;
import java.util.List;
import org.junit.jupiter.api.Test;

class DtrrReadinessServiceTest {

	private final DtrrReadinessService service = new DtrrReadinessService(new TaskDependencyGraphService(),
			new TaskScheduleAnalyzer());

	@Test
	void tripWithNoTasksIsFullyReady() {
		ReadinessReport r = service.assess(input("2026-04-01", noBudget(), List.of()));
		assertThat(r.score()).isEqualTo(100.0);
		assertThat(r.band()).isEqualTo(ReadinessBand.ON_TRACK);
		assertThat(r.atRisk()).isFalse();
	}

	@Test
	void healthyTripScoresHighAndFactorsAddUpToTheScore() {
		ReadinessReport r = service.assess(input("2026-04-10", budget("3000", "1000", "200"),
				List.of(task(1).done().build(), task(2).done().build(),
						task(3).deadline("2026-03-25").lead(3).cost("100").build()),
				edge(1, 3)));

		assertThat(r.atRisk()).isFalse();
		assertThat(r.scoreCapApplied()).isFalse();
		assertThat(r.band()).isEqualTo(ReadinessBand.ON_TRACK);
		assertThat(r.factors()).extracting(ReadinessFactor::name)
				.containsExactly("completion", "criticalPathHealth", "leadTimeSlack", "budgetCoverage");
		double sum = r.factors().stream().mapToDouble(ReadinessFactor::contribution).sum();
		assertThat(r.score()).isEqualTo(Math.round(sum * 10.0) / 10.0);
		assertThat(r.budgetShortfall()).isEqualByComparingTo("0");
	}

	@Test
	void completionFactorIsPriorityWeighted() {
		// weights: CRITICAL 4 done, LOW 1 open -> 4/5
		ReadinessReport r = service.assess(input("2026-04-10", noBudget(),
				List.of(task(1).priority(TaskPriority.CRITICAL).done().build(),
						task(2).priority(TaskPriority.LOW).deadline("2026-04-05").build())));
		ReadinessFactor completion = r.factors().getFirst();
		assertThat(completion.value()).isEqualTo(0.8);
	}

	@Test
	void hiddenPrerequisiteBottleneckIsFlaggedBeforeAnyDeadlinePasses() {
		// passport (21d) -> visa (10d) -> flight (1d); nothing is overdue, departure 03-25.
		ReadinessReport r = service.assess(input("2026-03-25", budget("4000", "1200", "300"),
				List.of(task(1).title("passport").deadline("2026-03-20").lead(21).priority(TaskPriority.HIGH).build(),
						task(2).title("visa").deadline("2026-03-22").lead(10).priority(TaskPriority.CRITICAL).build(),
						task(3).title("flight").deadline("2026-03-23").lead(1).build(),
						task(4).done().build(), task(5).done().build()),
				edge(1, 2), edge(2, 3)));

		assertThat(r.assessments()).noneMatch(TaskAssessment::overdue);
		assertThat(r.silentlyInfeasibleTasks()).extracting(TaskAssessment::taskId).containsExactly(1L, 2L, 3L);
		assertThat(r.atRisk()).isTrue();
		assertThat(r.score()).isLessThanOrEqualTo(49.0);
		assertThat(r.band()).isEqualTo(ReadinessBand.OFF_TRACK);
		assertThat(r.criticalIncompleteTasks()).extracting(TaskAssessment::taskId).containsExactly(1L, 2L, 3L);
		// passport and visa block downstream work; the flight does not, but it is on the critical path
		assertThat(r.criticalIncompleteTasks().get(0).blocksDownstream()).isTrue();
		assertThat(r.criticalIncompleteTasks().get(2).blocksDownstream()).isFalse();
		assertThat(r.criticalIncompleteTasks().get(2).onCriticalPath()).isTrue();
	}

	@Test
	void hardBlockerCapsAnOtherwiseGoodScore() {
		// 20 done HIGH tasks, 10 feasible tight tasks (float 2), and one task that cannot meet its deadline.
		List<com.travelaccountability.backend.task.TaskNode> tasks = new java.util.ArrayList<>();
		for (int i = 1; i <= 20; i++) {
			tasks.add(task(i).priority(TaskPriority.HIGH).done().build());
		}
		for (int i = 21; i <= 30; i++) {
			tasks.add(task(i).deadline("2026-03-04").lead(1).build());
		}
		tasks.add(task(31).deadline("2026-03-12").lead(14).build());

		ReadinessReport r = service.assess(input("2026-04-30", noBudget(), tasks));

		double uncapped = r.factors().stream().mapToDouble(ReadinessFactor::contribution).sum();
		assertThat(uncapped).isGreaterThan(49.0);
		assertThat(r.scoreCapApplied()).isTrue();
		assertThat(r.score()).isEqualTo(49.0);
		assertThat(r.band()).isEqualTo(ReadinessBand.OFF_TRACK);
	}

	@Test
	void effectiveStartDeadlineIsDeadlineMinusLeadDays() {
		ReadinessReport r = service.assess(input("2026-04-10", noBudget(),
				List.of(task(1).deadline("2026-03-12").lead(14).build())));
		TaskAssessment a = r.assessments().getFirst();

		assertThat(a.effectiveStartDeadline().toString()).isEqualTo("2026-02-26");
		assertThat(a.overdue()).isFalse();
		assertThat(a.infeasible()).isTrue();
		assertThat(a.floatDays()).isEqualTo(-3);
	}

	@Test
	void taskWithComfortableSlackIsNotCritical() {
		ReadinessReport r = service.assess(input("2026-04-10", noBudget(),
				List.of(task(1).deadline("2026-04-05").lead(2).build())));
		assertThat(r.criticalIncompleteTasks()).isEmpty();
		assertThat(r.atRisk()).isFalse();
	}

	@Test
	void taskThatBlocksDownstreamWorkIsCriticalEvenWithSlack() {
		ReadinessReport r = service.assess(input("2026-04-30", noBudget(),
				List.of(task(1).deadline("2026-04-10").lead(2).build(), task(2).deadline("2026-04-20").lead(2).build()),
				edge(1, 2)));
		assertThat(r.criticalIncompleteTasks()).extracting(TaskAssessment::taskId).containsExactly(1L);
	}

	@Test
	void optionalTasksNeverMakeTheTripAtRiskOnScheduleAlone() {
		ReadinessReport r = service.assess(input("2026-04-10", noBudget(),
				List.of(task(1).optional().deadline("2026-02-01").build())));
		assertThat(r.atRisk()).isFalse();
		assertThat(r.criticalIncompleteTasks()).isEmpty();
	}

	@Test
	void budgetShortfallCapsScoreAndFlagsRisk() {
		// available = 1000 - 800 - 100 = 100 against 300 of remaining cost -> shortfall 200
		ReadinessReport r = service.assess(input("2026-04-10", budget("1000", "800", "100"),
				List.of(task(1).deadline("2026-04-05").cost("300").build())));

		assertThat(r.budgetShortfall()).isEqualByComparingTo("200.00");
		assertThat(r.atRisk()).isTrue();
		assertThat(r.score()).isLessThanOrEqualTo(79.0);
		assertThat(r.factors().getLast().value()).isBetween(0.33, 0.34);
	}

	@Test
	void zeroOrNegativeAvailableFundsGiveZeroCoverageButNeverNegative() {
		// cap 500, spent 600 (overspent): available is negative
		ReadinessReport r = service.assess(input("2026-04-10", budget("500", "600", "0"),
				List.of(task(1).deadline("2026-04-05").cost("50").build())));
		assertThat(r.factors().getLast().value()).isEqualTo(0.0);
		assertThat(r.budgetShortfall()).isEqualByComparingTo("150.00");
	}

	@Test
	void missingCapIsNeutral() {
		ReadinessReport r = service.assess(input("2026-04-10", noBudget(),
				List.of(task(1).deadline("2026-04-05").cost("5000").build())));
		assertThat(r.factors().getLast().value()).isEqualTo(1.0);
		assertThat(r.budgetShortfall()).isEqualByComparingTo("0");
	}

	@Test
	void parametersMustSumToOne() {
		assertThatThrownBy(() -> new DtrrParameters(0.5, 0.5, 0.5, 0.5, DtrrParameters.defaults().priorityWeights(), 7,
				3, 49, 79)).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void sameInputAlwaysGivesSameReport() {
		ReadinessInput in = input("2026-03-25", budget("4000", "1200", "300"),
				List.of(task(1).deadline("2026-03-20").lead(21).build(), task(2).deadline("2026-03-22").lead(10).build()),
				edge(1, 2));
		assertThat(service.assess(in)).isEqualTo(service.assess(in));
	}
}
