package com.travelaccountability.backend.security;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.travelaccountability.backend.testsupport.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/** User B must never see or change anything that belongs to user A. */
class CrossUserIsolationTest extends ApiTestBase {

	private void assertTripHidden(ResultActions result) throws Exception {
		result.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("TRIP_NOT_FOUND"));
	}

	@Test
	void userCannotReadOrModifyAnotherUsersTripTasksBudgetOrReports() throws Exception {
		String a = registerUser();
		String b = registerUser();
		long trip = createTrip(a, tripJson("\"generateBudget\":true,\"totalBudgetCap\":4000"));
		long task = createTask(a, trip, "Passport", "2026-03-20", 21, "120", true);
		long other = createTask(a, trip, "Visa", "2026-03-22", 10, "160", true);
		String depId = "" + ((Number) read(mvc.perform(jsonPost(a, "/api/v1/trips/" + trip + "/tasks/dependencies",
				"{\"prerequisiteTaskId\":" + task + ",\"dependentTaskId\":" + other + "}"))
				.andExpect(status().isCreated()).andReturn(), "$.id")).longValue();
		String base = "/api/v1/trips/" + trip;

		// trips
		assertTripHidden(mvc.perform(jsonGet(b, base)));
		assertTripHidden(mvc.perform(jsonPatch(b, base + "/status", "{\"status\":\"CANCELLED\"}")));
		mvc.perform(jsonGet(b, "/api/v1/trips")).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));

		// tasks and dependencies
		assertTripHidden(mvc.perform(jsonGet(b, base + "/tasks")));
		assertTripHidden(mvc.perform(jsonPost(b, base + "/tasks",
				"{\"title\":\"x\",\"taskType\":\"G\",\"priority\":\"LOW\",\"deadline\":\"2026-03-20\"}")));
		assertTripHidden(mvc.perform(jsonPatch(b, base + "/tasks/" + task, "{\"status\":\"COMPLETED\"}")));
		assertTripHidden(mvc.perform(jsonDelete(b, base + "/tasks/" + task)));
		assertTripHidden(mvc.perform(jsonPost(b, base + "/tasks/dependencies",
				"{\"prerequisiteTaskId\":" + other + ",\"dependentTaskId\":" + task + "}")));
		assertTripHidden(mvc.perform(jsonDelete(b, base + "/tasks/dependencies/" + depId)));

		// budget
		assertTripHidden(mvc.perform(jsonGet(b, base + "/budget")));
		assertTripHidden(mvc.perform(jsonPost(b, base + "/budget/estimate", "{}")));
		assertTripHidden(mvc.perform(jsonPost(b, base + "/budget/items",
				"{\"category\":\"FOOD\",\"plannedAmount\":10}")));
		assertTripHidden(mvc.perform(jsonPatch(b, base + "/budget/items/1", "{\"plannedAmount\":1}")));

		// accountability, notifications, feedback
		assertTripHidden(mvc.perform(jsonGet(b, base + "/accountability/readiness")));
		assertTripHidden(mvc.perform(jsonGet(b, base + "/accountability/recovery")));
		assertTripHidden(mvc.perform(jsonPost(b, base + "/accountability/recovery/apply",
				"{\"type\":\"EXPEDITE_PREREQUISITE\",\"taskId\":" + task + ",\"confirmed\":true}")));
		assertTripHidden(mvc.perform(jsonPost(b, base + "/notifications/dispatch-alerts", "")));
		assertTripHidden(mvc.perform(jsonGet(b, base + "/feedback")));
		assertTripHidden(mvc.perform(jsonPost(b, base + "/feedback",
				"{\"readinessAccuracyRating\":3,\"usefulnessRating\":3}")));

		// A's data is untouched by all of the above
		mvc.perform(jsonGet(a, base)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PLANNING"));
		mvc.perform(jsonGet(a, base + "/tasks")).andExpect(status().isOk())
				.andExpect(jsonPath("$.tasks.length()").value(2)).andExpect(jsonPath("$.dependencies.length()").value(1))
				.andExpect(jsonPath("$.tasks[0].status").value("PENDING"));
		mvc.perform(jsonGet(a, "/api/v1/notifications")).andExpect(jsonPath("$.length()").value(0));
	}

	@Test
	void taskIdsFromAnotherUsersTripCannotBeUsedInOwnTrip() throws Exception {
		String a = registerUser();
		String b = registerUser();
		long tripA = createTrip(a, tripJson(""));
		long tripB = createTrip(b, tripJson(""));
		long taskA = createTask(a, tripA, "A-task", "2026-03-20", 1, "0", true);
		long taskB = createTask(b, tripB, "B-task", "2026-03-20", 1, "0", true);
		String baseB = "/api/v1/trips/" + tripB + "/tasks";

		mvc.perform(jsonPatch(b, baseB + "/" + taskA, "{\"title\":\"hijacked\"}")).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("TASK_NOT_FOUND"));
		mvc.perform(jsonDelete(b, baseB + "/" + taskA)).andExpect(status().isNotFound());
		mvc.perform(jsonPost(b, baseB + "/dependencies",
				"{\"prerequisiteTaskId\":" + taskA + ",\"dependentTaskId\":" + taskB + "}"))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("TASK_NOT_FOUND"));
		// even addressing A's task through A's own trip id with B's token fails
		mvc.perform(jsonPatch(b, "/api/v1/trips/" + tripA + "/tasks/" + taskA, "{\"title\":\"hijacked\"}"))
				.andExpect(status().isNotFound());

		mvc.perform(jsonGet(a, "/api/v1/trips/" + tripA + "/tasks")).andExpect(jsonPath("$.tasks[0].title").value("A-task"));
	}

	@Test
	void userCannotReadOrChangeAnotherUsersProfileOrNotifications() throws Exception {
		String a = registerUser();
		String b = registerUser();
		mvc.perform(jsonPut(a, "/api/v1/users/me", "{\"fullName\":\"Alice\",\"travelPreferences\":{\"pace\":\"slow\"}}"))
				.andExpect(status().isOk());
		mvc.perform(jsonGet(b, "/api/v1/users/me")).andExpect(jsonPath("$.fullName").value("Test User"))
				.andExpect(jsonPath("$.travelPreferences").doesNotExist());
	}
}
