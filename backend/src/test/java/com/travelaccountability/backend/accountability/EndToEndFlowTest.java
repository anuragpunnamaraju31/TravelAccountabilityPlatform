package com.travelaccountability.backend.accountability;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.travelaccountability.backend.testsupport.ApiTestBase;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Whole journey through the HTTP API. The fixed test clock says today is 2026-03-01; the trip departs
 * 2026-03-25. Passport (21 days) -> visa (10 days) -> flight (1 day) cannot fit, although no deadline
 * has passed yet.
 */
class EndToEndFlowTest extends ApiTestBase {

	@Test
	void createTripTasksDependenciesReadinessRecoveryAndApply() throws Exception {
		String token = registerUser();

		// 1. trip with generated budget (currency normalised to upper case)
		MvcResult created = mvc.perform(jsonPost(token, "/api/v1/trips",
				tripJson("\"totalBudgetCap\":100000,\"currencyCode\":\"eur\",\"generateBudget\":true")))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.currencyCode").value("EUR"))
				.andExpect(jsonPath("$.status").value("PLANNING")).andReturn();
		long trip = ((Number) read(created, "$.id")).longValue();
		String base = "/api/v1/trips/" + trip;

		MvcResult budgetBefore = mvc.perform(jsonGet(token, base + "/budget")).andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(7)).andReturn();
		BigDecimal reserveBefore = new BigDecimal(read(budgetBefore, "$.reserveRemaining").toString());
		assertThat(reserveBefore).isGreaterThan(new BigDecimal("100"));

		// 2. tasks
		long passport = createTask(token, trip, "Renew passport", "2026-03-20", 21, "120", true);
		long visa = createTask(token, trip, "Visa application", "2026-03-22", 10, "160", true);
		long flight = createTask(token, trip, "Book flight", "2026-03-23", 1, "500", true);

		// 3. a cyclic dependency is rejected with the cycle path; a self-loop too
		mvc.perform(jsonPost(token, base + "/tasks/dependencies",
				"{\"prerequisiteTaskId\":" + passport + ",\"dependentTaskId\":" + visa + "}")).andExpect(status().isCreated());
		mvc.perform(jsonPost(token, base + "/tasks/dependencies",
				"{\"prerequisiteTaskId\":" + visa + ",\"dependentTaskId\":" + flight + "}")).andExpect(status().isCreated());

		MvcResult cycle = mvc.perform(jsonPost(token, base + "/tasks/dependencies",
				"{\"prerequisiteTaskId\":" + flight + ",\"dependentTaskId\":" + passport + "}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DEPENDENCY_CYCLE"))
				.andExpect(jsonPath("$.status").value(400)).andReturn();
		List<Number> path = read(cycle, "$.details.cycle");
		assertThat(path.stream().map(Number::longValue).toList())
				.containsExactly(flight, passport, visa, flight);

		mvc.perform(jsonPost(token, base + "/tasks/dependencies",
				"{\"prerequisiteTaskId\":" + passport + ",\"dependentTaskId\":" + passport + "}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DEPENDENCY_CYCLE"));

		// 4. tasks come back in execution order with derived statuses
		mvc.perform(jsonGet(token, base + "/tasks")).andExpect(status().isOk())
				.andExpect(jsonPath("$.executionOrder[0]").value(passport))
				.andExpect(jsonPath("$.executionOrder[2]").value(flight))
				.andExpect(jsonPath("$.tasks[0].effectiveStatus").value("PENDING"))
				.andExpect(jsonPath("$.tasks[1].effectiveStatus").value("BLOCKED"))
				.andExpect(jsonPath("$.tasks[1].blockingPrerequisiteIds[0]").value(passport))
				.andExpect(jsonPath("$.tasks[2].effectiveStatus").value("BLOCKED"))
				.andExpect(jsonPath("$.tasks[0].effectiveStartDeadline").value("2026-02-27"))
				.andExpect(jsonPath("$.dependencies.length()").value(2));

		// 5. readiness: silently infeasible, nothing overdue yet
		MvcResult readiness = mvc.perform(jsonGet(token, base + "/accountability/readiness"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.evaluatedOn").value("2026-03-01"))
				.andExpect(jsonPath("$.daysToDeparture").value(24))
				.andExpect(jsonPath("$.report.strategy").value("DTRR"))
				.andExpect(jsonPath("$.report.atRisk").value(true))
				.andExpect(jsonPath("$.report.band").value("OFF_TRACK"))
				.andExpect(jsonPath("$.report.factors.length()").value(4))
				.andExpect(jsonPath("$.report.criticalIncompleteTasks.length()").value(3))
				.andExpect(jsonPath("$.report.assessments[0].effectiveStartDeadline").value("2026-02-27"))
				.andExpect(jsonPath("$.report.assessments[?(@.overdue == true)]").isEmpty()).andReturn();
		double scoreBefore = ((Number) read(readiness, "$.report.score")).doubleValue();
		assertThat(scoreBefore).isLessThanOrEqualTo(49.0);

		// 6. recovery suggestions: expediting the passport is feasible
		mvc.perform(jsonGet(token, base + "/accountability/recovery")).andExpect(status().isOk())
				.andExpect(jsonPath("$.plan.feasible[?(@.type == 'EXPEDITE_PREREQUISITE' && @.taskId == " + passport
						+ ")]").isNotEmpty())
				.andExpect(jsonPath("$.plan.rejected").isArray());

		// 7. nothing happens without explicit confirmation, and made-up actions are refused
		mvc.perform(jsonPost(token, base + "/accountability/recovery/apply",
				"{\"type\":\"EXPEDITE_PREREQUISITE\",\"taskId\":" + passport + ",\"confirmed\":false}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("CONFIRMATION_REQUIRED"));
		mvc.perform(jsonPost(token, base + "/accountability/recovery/apply",
				"{\"type\":\"DROP_OPTIONAL_TASK\",\"taskId\":" + passport + ",\"confirmed\":true}"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RECOVERY_ACTION_NOT_AVAILABLE"));
		mvc.perform(jsonGet(token, base + "/tasks")).andExpect(jsonPath("$.tasks[0].estimatedLeadDays").value(21));

		// 8. alerts are generated for the at-risk tasks (logged only: no SMTP configured in tests)
		mvc.perform(jsonPost(token, base + "/notifications/dispatch-alerts", "")).andExpect(status().isOk())
				.andExpect(jsonPath("$.alertCount").value(3)).andExpect(jsonPath("$.notification.status").value("LOGGED"))
				.andExpect(jsonPath("$.notification.sentAt").doesNotExist());
		mvc.perform(jsonGet(token, "/api/v1/notifications")).andExpect(jsonPath("$.length()").value(1));

		// 9. the traveller confirms the passport expedite
		MvcResult applied = mvc.perform(jsonPost(token, base + "/accountability/recovery/apply",
				"{\"type\":\"EXPEDITE_PREREQUISITE\",\"taskId\":" + passport + ",\"confirmed\":true}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.applied.type").value("EXPEDITE_PREREQUISITE"))
				.andExpect(jsonPath("$.readiness.report.atRisk").value(false))
				.andExpect(jsonPath("$.readiness.report.assessments[?(@.infeasible == true)]").isEmpty()).andReturn();
		assertThat(((Number) read(applied, "$.readiness.report.score")).doubleValue()).isGreaterThan(scoreBefore);

		// 10. the effect is persisted deterministically: shorter lead time, surcharge moved from the reserve
		MvcResult passportTask = mvc.perform(jsonGet(token, base + "/tasks")).andExpect(status().isOk())
				.andExpect(jsonPath("$.tasks[0].id").value(passport))
				.andExpect(jsonPath("$.tasks[0].estimatedLeadDays").value(11)).andReturn();
		BigDecimal newCost = new BigDecimal(read(passportTask, "$.tasks[0].estimatedCost").toString());
		BigDecimal surcharge = newCost.subtract(new BigDecimal("120"));
		assertThat(surcharge).isEqualByComparingTo("500.00"); // 50% of 120 is below the INR minimum expedite fee of 500

		MvcResult budgetAfter = mvc.perform(jsonGet(token, base + "/budget")).andExpect(status().isOk()).andReturn();
		BigDecimal reserveAfter = new BigDecimal(read(budgetAfter, "$.reserveRemaining").toString());
		assertThat(reserveBefore.subtract(reserveAfter)).isEqualByComparingTo(surcharge);

		// 11. the same action is no longer needed, so applying it again is refused
		mvc.perform(jsonPost(token, base + "/accountability/recovery/apply",
				"{\"type\":\"EXPEDITE_PREREQUISITE\",\"taskId\":" + passport + ",\"confirmed\":true}"))
				.andExpect(status().isConflict());
	}

	@Test
	void applyingDropOptionalAndRescheduleActionsPersistsThem() throws Exception {
		String token = registerUser();
		// today 2026-03-01, departure 2026-03-25, cap 1000 with a 100 reserve, funds for tasks = 1000-0-100 = 900
		long trip = createTrip(token, tripJson("\"totalBudgetCap\":1000"));
		String base = "/api/v1/trips/" + trip;
		mvc.perform(jsonPost(token, base + "/budget/items", "{\"category\":\"EMERGENCY_RESERVE\",\"plannedAmount\":100}"))
				.andExpect(status().isCreated());

		long mandatory = createTask(token, trip, "Pay deposit", "2026-03-15", 2, "800", true);
		long optional = createTask(token, trip, "Guided tour", "2026-03-20", 2, "300", false);

		// required 1100 vs 900 -> shortfall 200; dropping the optional 300 task fixes it
		mvc.perform(jsonGet(token, base + "/accountability/readiness")).andExpect(jsonPath("$.report.atRisk").value(true))
				.andExpect(jsonPath("$.report.budgetShortfall").value(200.0));
		mvc.perform(jsonPost(token, base + "/accountability/recovery/apply",
				"{\"type\":\"DROP_OPTIONAL_TASK\",\"taskId\":" + optional + ",\"confirmed\":true}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.readiness.report.atRisk").value(false))
				.andExpect(jsonPath("$.readiness.report.budgetShortfall").value(0.0));
		mvc.perform(jsonGet(token, base + "/tasks")).andExpect(jsonPath("$.tasks[?(@.id == " + optional + ")].status")
				.value("SKIPPED"));
		assertThat(mandatory).isNotEqualTo(optional);
	}
}
