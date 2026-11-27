package com.travelaccountability.backend.accountability;

import static com.travelaccountability.backend.testsupport.Fixtures.budget;
import static com.travelaccountability.backend.testsupport.Fixtures.d;
import static com.travelaccountability.backend.testsupport.Fixtures.edge;
import static com.travelaccountability.backend.testsupport.Fixtures.input;
import static com.travelaccountability.backend.testsupport.Fixtures.noBudget;
import static com.travelaccountability.backend.testsupport.Fixtures.task;
import static org.assertj.core.api.Assertions.assertThat;

import com.travelaccountability.backend.accountability.RecoveryPlan.RecoveryAction;
import com.travelaccountability.backend.accountability.RecoveryPlan.RecoveryActionType;
import com.travelaccountability.backend.accountability.RecoveryPlan.RejectedAction;
import com.travelaccountability.backend.task.TaskDependencyGraphService;
import com.travelaccountability.backend.task.TaskScheduleAnalyzer;
import java.util.List;
import org.junit.jupiter.api.Test;

class DeterministicRecoveryPlannerTest {

	private final DeterministicRecoveryPlanner planner = new DeterministicRecoveryPlanner(
			new TaskDependencyGraphService(), new TaskScheduleAnalyzer(), RecoveryParameters.defaults());

	private static List<RecoveryAction> ofType(RecoveryPlan plan, RecoveryActionType type) {
		return plan.feasible().stream().filter(a -> a.type() == type).toList();
	}

	private static List<RejectedAction> rejectedOfType(RecoveryPlan plan, RecoveryActionType type) {
		return plan.rejected().stream().filter(a -> a.type() == type).toList();
	}

	@Test
	void healthyTripNeedsNoRecovery() {
		RecoveryPlan plan = planner.plan(input("2026-04-10", budget("3000", "500", "200"),
				List.of(task(1).deadline("2026-03-25").lead(2).cost("100").build())));
		assertThat(plan.feasible()).isEmpty();
		assertThat(plan.rejected()).isEmpty();
	}

	@Test
	void expeditesInfeasibleTaskWhenReserveAllowsIt() {
		// lead 14, deadline 03-12 -> infeasible by 3 days. Expedite saves 7 days, surcharge max(50% of 100, 50) = 50.
		RecoveryPlan plan = planner.plan(input("2026-03-30", budget("3000", "800", "200"),
				List.of(task(1).title("vaccination").deadline("2026-03-12").lead(14).cost("100").build())));

		assertThat(ofType(plan, RecoveryActionType.EXPEDITE_PREREQUISITE)).singleElement().satisfies(a -> {
			assertThat(a.taskId()).isEqualTo(1L);
			assertThat(a.leadDaysSaved()).isEqualTo(7);
			assertThat(a.reserveCost()).isEqualByComparingTo("50.00");
			assertThat(a.fullyResolves()).isTrue();
		});
	}

	@Test
	void rejectsExpediteThatExceedsTheEmergencyReserve() {
		// same task, but surcharge 50 > reserve 40
		RecoveryPlan plan = planner.plan(input("2026-03-30", budget("3000", "800", "40"),
				List.of(task(1).deadline("2026-03-12").lead(14).cost("100").build())));

		assertThat(ofType(plan, RecoveryActionType.EXPEDITE_PREREQUISITE)).isEmpty();
		assertThat(rejectedOfType(plan, RecoveryActionType.EXPEDITE_PREREQUISITE)).singleElement()
				.satisfies(r -> assertThat(r.reason()).contains("exceeds available emergency reserve"));
	}

	@Test
	void rejectsExpediteThatStillFinishesAfterDeparture() {
		// lead 80 -> expedited 40 -> finishes 04-10, after departure 04-01, even with ample reserve
		RecoveryPlan plan = planner.plan(input("2026-04-01", budget("9000", "0", "1000"),
				List.of(task(1).deadline("2026-03-20").lead(80).cost("100").build())));

		assertThat(ofType(plan, RecoveryActionType.EXPEDITE_PREREQUISITE)).isEmpty();
		assertThat(rejectedOfType(plan, RecoveryActionType.EXPEDITE_PREREQUISITE)).singleElement()
				.satisfies(r -> assertThat(r.reason()).contains("after departure"));
	}

	@Test
	void rejectsExpediteThatDoesNotImproveTheSchedule() {
		// 1-day lead cannot be shortened by 50% (floors to 0 days)
		RecoveryPlan plan = planner.plan(input("2026-03-30", budget("3000", "0", "500"),
				List.of(task(1).deadline("2026-03-01").lead(1).build())));

		assertThat(ofType(plan, RecoveryActionType.EXPEDITE_PREREQUISITE)).isEmpty();
		assertThat(rejectedOfType(plan, RecoveryActionType.EXPEDITE_PREREQUISITE)).singleElement()
				.satisfies(r -> assertThat(r.reason()).contains("too short"));
	}

	@Test
	void expeditesTheBottleneckPrerequisiteNotTheWholeChain() {
		// passport (21d) -> visa (10d) -> flight (1d); expediting the passport (saves 10d) fixes the whole chain.
		RecoveryPlan plan = planner.plan(input("2026-03-25", budget("4000", "1200", "300"),
				List.of(task(1).title("passport").deadline("2026-03-20").lead(21).cost("120").build(),
						task(2).title("visa").deadline("2026-03-22").lead(10).cost("160").build(),
						task(3).title("flight").deadline("2026-03-23").lead(1).cost("500").build()),
				edge(1, 2), edge(2, 3)));

		List<RecoveryAction> expedites = ofType(plan, RecoveryActionType.EXPEDITE_PREREQUISITE);
		assertThat(expedites).extracting(RecoveryAction::taskId).contains(1L);
		RecoveryAction passport = expedites.stream().filter(a -> a.taskId() == 1L).findFirst().orElseThrow();
		assertThat(passport.fullyResolves()).isTrue();
		assertThat(passport.reserveCost()).isLessThanOrEqualTo(new java.math.BigDecimal("300"));
	}

	@Test
	void reschedulesInfeasibleDependentOnlyWithinDeparture() {
		// A (10d, deadline 03-12) -> B (5d, deadline 03-14): B can finish 03-16 at the earliest.
		var tasks = List.of(task(1).deadline("2026-03-12").lead(10).build(), task(2).deadline("2026-03-14").lead(5).build());

		RecoveryPlan within = planner.plan(input("2026-04-01", noBudget(), tasks, edge(1, 2)));
		assertThat(ofType(within, RecoveryActionType.RESCHEDULE_DEPENDENT)).singleElement().satisfies(a -> {
			assertThat(a.taskId()).isEqualTo(2L);
			assertThat(a.newDeadline()).isEqualTo(d("2026-03-16"));
		});

		RecoveryPlan beyond = planner.plan(input("2026-03-15", noBudget(), tasks, edge(1, 2)));
		assertThat(ofType(beyond, RecoveryActionType.RESCHEDULE_DEPENDENT)).isEmpty();
		assertThat(rejectedOfType(beyond, RecoveryActionType.RESCHEDULE_DEPENDENT)).singleElement()
				.satisfies(r -> assertThat(r.reason()).contains("after departure"));
	}

	@Test
	void everyActionIsRejectedWhenNoDaysRemainBeforeDeparture() {
		// departure is today
		RecoveryPlan plan = planner.plan(input("2026-03-01", budget("3000", "0", "500"),
				List.of(task(1).deadline("2026-03-05").lead(6).cost("100").build(),
						task(2).deadline("2026-03-05").lead(2).build()),
				edge(1, 2)));

		assertThat(plan.feasible()).noneMatch(a -> a.type() == RecoveryActionType.EXPEDITE_PREREQUISITE
				|| a.type() == RecoveryActionType.RESCHEDULE_DEPENDENT);
		assertThat(plan.rejected()).isNotEmpty();
	}

	@Test
	void reallocatesReserveToCoverShortfallFullyOrPartially() {
		var tasks = List.of(task(1).deadline("2026-04-05").cost("600").build());

		// cap 1000, spent 400, reserve 100 -> available 500 vs 600 -> shortfall 100, reserve covers it
		RecoveryPlan full = planner.plan(input("2026-04-10", budget("1000", "400", "100"), tasks));
		assertThat(ofType(full, RecoveryActionType.REALLOCATE_RESERVE_BUDGET)).singleElement().satisfies(a -> {
			assertThat(a.budgetRelief()).isEqualByComparingTo("100.00");
			assertThat(a.fullyResolves()).isTrue();
		});

		// reserve only 60 of the 100 needed: partial
		RecoveryPlan partial = planner.plan(input("2026-04-10", budget("1000", "440", "60"), tasks));
		assertThat(ofType(partial, RecoveryActionType.REALLOCATE_RESERVE_BUDGET)).singleElement().satisfies(a -> {
			assertThat(a.budgetRelief()).isEqualByComparingTo("60.00");
			assertThat(a.fullyResolves()).isFalse();
		});
	}

	@Test
	void rejectsReserveReallocationWhenNoReserveRemains() {
		RecoveryPlan plan = planner.plan(input("2026-04-10", budget("1000", "500", "0"),
				List.of(task(1).deadline("2026-04-05").cost("600").build())));

		assertThat(ofType(plan, RecoveryActionType.REALLOCATE_RESERVE_BUDGET)).isEmpty();
		assertThat(rejectedOfType(plan, RecoveryActionType.REALLOCATE_RESERVE_BUDGET)).hasSize(1);
	}

	@Test
	void offersToDropOptionalTaskWhenBudgetIsShort() {
		// shortfall = (300 + 250) - (1000 - 650 - 50) = 250; dropping the optional 250 task closes it
		RecoveryPlan plan = planner.plan(input("2026-04-10", budget("1000", "650", "50"),
				List.of(task(1).deadline("2026-04-05").cost("300").build(),
						task(2).optional().deadline("2026-04-05").cost("250").build())));

		assertThat(ofType(plan, RecoveryActionType.DROP_OPTIONAL_TASK)).singleElement().satisfies(a -> {
			assertThat(a.taskId()).isEqualTo(2L);
			assertThat(a.budgetRelief()).isEqualByComparingTo("250.00");
			assertThat(a.fullyResolves()).isTrue();
		});
	}

	@Test
	void neverSuggestsDroppingMandatoryTasks() {
		RecoveryPlan plan = planner.plan(input("2026-04-10", budget("100", "100", "0"),
				List.of(task(1).deadline("2026-04-05").cost("300").build())));
		assertThat(ofType(plan, RecoveryActionType.DROP_OPTIONAL_TASK)).isEmpty();
	}

	@Test
	void everyFeasibleActionRespectsReserveAndDeparture() {
		var in = input("2026-03-30", budget("3000", "1900", "100"),
				List.of(task(1).deadline("2026-03-10").lead(12).cost("80").build(),
						task(2).deadline("2026-03-09").lead(10).cost("400").build(),
						task(3).optional().deadline("2026-03-20").lead(2).cost("250").build()));
		RecoveryPlan plan = planner.plan(in);

		assertThat(plan.feasible()).isNotEmpty();
		for (RecoveryAction a : plan.feasible()) {
			assertThat(a.reserveCost()).isLessThanOrEqualTo(in.budget().reserveRemaining());
			if (a.newDeadline() != null) {
				assertThat(a.newDeadline()).isBeforeOrEqualTo(in.departure());
			}
		}
		// the 400-cost task needs a 200 surcharge: over the 100 reserve
		assertThat(rejectedOfType(plan, RecoveryActionType.EXPEDITE_PREREQUISITE))
				.anySatisfy(r -> assertThat(r.taskId()).isEqualTo(2L));
	}

	@Test
	void isDeterministic() {
		var in = input("2026-03-25", budget("4000", "1200", "300"),
				List.of(task(1).deadline("2026-03-20").lead(21).cost("120").build(),
						task(2).deadline("2026-03-22").lead(10).cost("160").build()),
				edge(1, 2));
		assertThat(planner.plan(in)).isEqualTo(planner.plan(in));
	}
}
