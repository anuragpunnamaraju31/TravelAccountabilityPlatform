package com.travelaccountability.backend.task;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.travelaccountability.backend.testsupport.ApiTestBase;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

class VerificationAndDepartureGateTest extends ApiTestBase {

	private long starterTrip(String token) throws Exception {
		return createTrip(token, tripJsonWithStarterTasks(""));
	}

	private List<Integer> executionOrder(String token, long trip) throws Exception {
		MvcResult r = mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/tasks")).andExpect(status().isOk()).andReturn();
		return read(r, "$.executionOrder");
	}

	private static String patchStatus(String status) {
		return "{\"status\":\"" + status + "\"}";
	}

	@Test
	void creatingATripGeneratesTheDependencyLinkedStarterTimelineByDefault() throws Exception {
		String t = registerUser();
		long trip = starterTrip(t);
		mvc.perform(jsonGet(t, "/api/v1/trips/" + trip + "/tasks")).andExpect(status().isOk())
				.andExpect(jsonPath("$.tasks", hasSize(5))).andExpect(jsonPath("$.dependencies", hasSize(5)))
				.andExpect(jsonPath("$.tasks[0].title").value("Verify government photo ID for all travellers"))
				.andExpect(jsonPath("$.tasks[0].effectiveStatus").value("PENDING"))
				.andExpect(jsonPath("$.tasks[1].title").value("Book flights to Lisbon"))
				.andExpect(jsonPath("$.tasks[1].effectiveStatus").value("BLOCKED"))
				.andExpect(jsonPath("$.tasks[4].title").value("Plan local transit and finish packing"))
				.andExpect(jsonPath("$.tasks[0].verificationReference").doesNotExist());
		mvc.perform(jsonGet(t, "/api/v1/trips/" + trip)).andExpect(jsonPath("$.currencyCode").value("INR"));
	}

	@Test
	void starterTasksCanBeDisabled() throws Exception {
		String t = registerUser();
		long trip = createTrip(t, tripJson(""));
		mvc.perform(jsonGet(t, "/api/v1/trips/" + trip + "/tasks")).andExpect(jsonPath("$.tasks", hasSize(0)));
	}

	@Test
	void highPriorityMandatoryTasksNeedProofAndTheProofIsStamped() throws Exception {
		String t = registerUser();
		long trip = starterTrip(t);
		String base = "/api/v1/trips/" + trip + "/tasks/";
		long idTask = executionOrder(t, trip).get(0);

		mvc.perform(jsonPatch(t, base + idTask, patchStatus("COMPLETED"))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VERIFICATION_REFERENCE_REQUIRED"))
				.andExpect(jsonPath("$.message").value(containsString("PNR")));
		mvc.perform(jsonPatch(t, base + idTask, "{\"status\":\"COMPLETED\",\"verificationReference\":\"   \"}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VERIFICATION_REFERENCE_REQUIRED"));

		mvc.perform(jsonPatch(t, base + idTask, "{\"status\":\"COMPLETED\",\"verificationReference\":\"  Aadhaar checked  \"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("COMPLETED"))
				.andExpect(jsonPath("$.verificationReference").value("Aadhaar checked"))
				.andExpect(jsonPath("$.verifiedAt").exists()).andExpect(jsonPath("$.completedAt").exists());

		// reopening discards the proof
		mvc.perform(jsonPatch(t, base + idTask, patchStatus("PENDING"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.verificationReference").doesNotExist()).andExpect(jsonPath("$.verifiedAt").doesNotExist());
	}

	@Test
	void lowerPriorityOrOptionalTasksDoNotNeedProofAndPrerequisitesStillComeFirst() throws Exception {
		String t = registerUser();
		long trip = createTrip(t, tripJson(""));
		String base = "/api/v1/trips/" + trip + "/tasks";
		MvcResult low = mvc.perform(jsonPost(t, base,
				"{\"title\":\"Pack\",\"taskType\":\"PACKING\",\"priority\":\"LOW\",\"deadline\":\"2026-03-20\"}"))
				.andExpect(status().isCreated()).andReturn();
		long lowId = ((Number) read(low, "$.id")).longValue();
		mvc.perform(jsonPatch(t, base + "/" + lowId, patchStatus("COMPLETED"))).andExpect(status().isOk());

		long optionalHigh = createTask(t, trip, "Spa", "2026-03-20", 1, "0", false);
		mvc.perform(jsonPatch(t, base + "/" + optionalHigh, patchStatus("COMPLETED"))).andExpect(status().isOk());

		// the prerequisite rule is evaluated before the proof rule (409 is more actionable than 400)
		long first = createTask(t, trip, "First", "2026-03-10", 1, "0", true);
		long second = createTask(t, trip, "Second", "2026-03-12", 1, "0", true);
		mvc.perform(jsonPost(t, base + "/dependencies",
				"{\"prerequisiteTaskId\":" + first + ",\"dependentTaskId\":" + second + "}")).andExpect(status().isCreated());
		mvc.perform(jsonPatch(t, base + "/" + second, patchStatus("COMPLETED"))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PREREQUISITES_INCOMPLETE"));
	}

	@Test
	void departureGateRefusesUntilEveryMandatoryTaskIsCompletedAndVerified() throws Exception {
		String t = registerUser();
		long trip = starterTrip(t);
		String statusUrl = "/api/v1/trips/" + trip + "/status";

		for (String target : List.of("READY", "IN_PROGRESS")) {
			mvc.perform(jsonPatch(t, statusUrl, patchStatus(target))).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("DEPARTURE_GATE_BLOCKED"))
					.andExpect(jsonPath("$.details.blockingTaskTitles", hasSize(5)))
					.andExpect(jsonPath("$.details.blockingTaskTitles", hasItem("Book flights to Lisbon")))
					.andExpect(jsonPath("$.details.blockingTasks[0].reason").exists());
		}
		mvc.perform(jsonGet(t, "/api/v1/trips/" + trip)).andExpect(jsonPath("$.status").value("PLANNING"));

		// complete all but the last task: the gate names exactly the remaining one
		List<Integer> order = executionOrder(t, trip);
		for (int i = 0; i < 4; i++) {
			mvc.perform(jsonPatch(t, "/api/v1/trips/" + trip + "/tasks/" + order.get(i),
					"{\"status\":\"COMPLETED\",\"verificationReference\":\"REF-" + i + "\"}")).andExpect(status().isOk());
		}
		mvc.perform(jsonPatch(t, statusUrl, patchStatus("READY"))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.details.blockingTaskTitles", hasSize(1)))
				.andExpect(jsonPath("$.details.blockingTaskTitles[0]").value("Plan local transit and finish packing"));

		// MEDIUM priority needs no proof
		mvc.perform(jsonPatch(t, "/api/v1/trips/" + trip + "/tasks/" + order.get(4), patchStatus("COMPLETED")))
				.andExpect(status().isOk());

		mvc.perform(jsonPatch(t, statusUrl, patchStatus("READY"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("READY"));
		mvc.perform(jsonPatch(t, statusUrl, patchStatus("IN_PROGRESS"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("IN_PROGRESS"));
		// a started trip cannot go back to planning, but can finish
		mvc.perform(jsonPatch(t, statusUrl, patchStatus("PLANNING"))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
		mvc.perform(jsonPatch(t, statusUrl, patchStatus("COMPLETED"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("COMPLETED"));
	}

	@Test
	void aCompletedTaskWithoutProofThatLaterBecomesHighPriorityStillBlocksTheGate() throws Exception {
		String t = registerUser();
		long trip = createTrip(t, tripJson(""));
		String base = "/api/v1/trips/" + trip + "/tasks";
		String statusUrl = "/api/v1/trips/" + trip + "/status";
		MvcResult r = mvc.perform(jsonPost(t, base,
				"{\"title\":\"Buy tickets\",\"taskType\":\"BOOKING\",\"priority\":\"LOW\",\"deadline\":\"2026-03-20\"}"))
				.andExpect(status().isCreated()).andReturn();
		long id = ((Number) read(r, "$.id")).longValue();
		mvc.perform(jsonPatch(t, base + "/" + id, patchStatus("COMPLETED"))).andExpect(status().isOk());
		mvc.perform(jsonPatch(t, statusUrl, patchStatus("READY"))).andExpect(status().isOk());
		mvc.perform(jsonPatch(t, statusUrl, patchStatus("PREPARING"))).andExpect(status().isOk());

		mvc.perform(jsonPatch(t, base + "/" + id, "{\"priority\":\"CRITICAL\"}")).andExpect(status().isOk());
		mvc.perform(jsonPatch(t, statusUrl, patchStatus("IN_PROGRESS"))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.details.blockingTasks[0].reason").value("UNVERIFIED"));

		mvc.perform(jsonPatch(t, base + "/" + id, "{\"verificationReference\":\"PNR 1234567890\"}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.verificationReference").value("PNR 1234567890"));
		mvc.perform(jsonPatch(t, statusUrl, patchStatus("IN_PROGRESS"))).andExpect(status().isOk());
	}

	@Test
	void anotherUsersTripCannotBeStartedOrVerified() throws Exception {
		String a = registerUser();
		String b = registerUser();
		long trip = starterTrip(a);
		long taskId = executionOrder(a, trip).get(0);
		mvc.perform(jsonPatch(b, "/api/v1/trips/" + trip + "/status", patchStatus("IN_PROGRESS"))).andExpect(status().isNotFound());
		mvc.perform(jsonPatch(b, "/api/v1/trips/" + trip + "/tasks/" + taskId,
				"{\"status\":\"COMPLETED\",\"verificationReference\":\"x\"}")).andExpect(status().isNotFound());
	}

	@Test
	void destinationCoordinatesAreStoredReturnedAndValidated() throws Exception {
		String t = registerUser();
		MvcResult ok = mvc.perform(jsonPost(t, "/api/v1/trips", tripJson("\"destinationLat\":30.0869,\"destinationLng\":78.2676")))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.destinationLat").value(30.0869))
				.andExpect(jsonPath("$.destinationLng").value(78.2676)).andReturn();
		assertThat(((Number) read(ok, "$.id")).longValue()).isPositive();
		mvc.perform(jsonPost(t, "/api/v1/trips", tripJson("\"destinationLat\":30.0869"))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_COORDINATES"));
		mvc.perform(jsonPost(t, "/api/v1/trips", tripJson("\"destinationLat\":95,\"destinationLng\":10"))).andExpect(status().isBadRequest());
	}
}
