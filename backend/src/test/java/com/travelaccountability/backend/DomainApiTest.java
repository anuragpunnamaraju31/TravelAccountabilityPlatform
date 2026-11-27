package com.travelaccountability.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.travelaccountability.backend.testsupport.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** Validation, business rules and error envelope across the remaining endpoints. */
class DomainApiTest extends ApiTestBase {

	@Test
	void tripValidationUsesTheErrorEnvelope() throws Exception {
		String t = registerUser();
		mvc.perform(jsonPost(t, "/api/v1/trips", "{}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.details.fields.title").exists())
				.andExpect(jsonPath("$.details.fields.startDate").exists())
				.andExpect(jsonPath("$.details.fields.travelMode").exists());

		mvc.perform(jsonPost(t, "/api/v1/trips", tripJson("\"currencyCode\":\"EURO\"")))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.details.fields.currencyCode").exists());
		mvc.perform(jsonPost(t, "/api/v1/trips", tripJson("\"totalBudgetCap\":-5")))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.details.fields.totalBudgetCap").exists());

		String backwards = tripJson("").replace("2026-03-30", "2026-03-20");
		mvc.perform(jsonPost(t, "/api/v1/trips", backwards)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_DATES"));

		mvc.perform(jsonPost(t, "/api/v1/trips", "{not json")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
		mvc.perform(jsonPost(t, "/api/v1/trips", tripJson("").replace("FLIGHT", "TELEPORT")))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
		mvc.perform(jsonGet(t, "/api/v1/trips/abc")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
		mvc.perform(jsonGet(t, "/api/v1/nothing-here")).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		mvc.perform(MockMvcRequestBuilders.put("/api/v1/trips").header("Authorization", "Bearer " + t)
				.contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isMethodNotAllowed());
	}

	@Test
	void generatedBudgetItemsMatchTheDeterministicEstimateForTheChosenTier() throws Exception {
		String t = registerUser();
		long trip = createTrip(t, tripJson("\"generateBudget\":true,\"reservePercent\":0.10"));
		// 6 days (03-25..03-30), 2 travellers, flight, standard, RECOMMENDED: same figures as the calculator test
		MvcResult est = mvc.perform(jsonPost(t, "/api/v1/trips/" + trip + "/budget/estimate", "{\"reservePercent\":0.10}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.tripBudgetTier").value("RECOMMENDED"))
				.andExpect(jsonPath("$.estimate.currencyCode").value("INR"))
				.andExpect(jsonPath("$.estimate.tiers.MINIMUM.total").exists())
				.andExpect(jsonPath("$.estimate.tiers.PREMIUM.total").exists())
				.andExpect(jsonPath("$.estimate.tiers.RECOMMENDED.byCategory.length()").value(7)).andReturn();
		Number recommendedTotal = read(est, "$.estimate.tiers.RECOMMENDED.total");

		MvcResult summary = mvc.perform(jsonGet(t, "/api/v1/trips/" + trip + "/budget")).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalActual").value(0.0)).andReturn();
		assertThat(((Number) read(summary, "$.totalPlanned")).doubleValue()).isEqualTo(recommendedTotal.doubleValue());
	}

	@Test
	void budgetPreviewWorksBeforeATripExistsAndMatchesTheTripEstimate() throws Exception {
		String t = registerUser();
		String preview = "{\"startDate\":\"2026-03-25\",\"endDate\":\"2026-03-30\",\"travelerCount\":2,"
				+ "\"travelMode\":\"FLIGHT\",\"accommodationTier\":\"STANDARD\",\"currencyCode\":\"usd\"}";
		MvcResult pre = mvc.perform(jsonPost(t, "/api/v1/budget/preview", preview)).andExpect(status().isOk())
				.andExpect(jsonPath("$.estimate.currencyCode").value("USD"))
				.andExpect(jsonPath("$.estimate.tiers.MINIMUM.total").exists())
				.andExpect(jsonPath("$.tripBudgetTier").doesNotExist()).andReturn();
		long trip = createTrip(t, tripJson(""));
		MvcResult real = mvc.perform(jsonPost(t, "/api/v1/trips/" + trip + "/budget/estimate", "")).andReturn();
		assertThat(((Number) read(pre, "$.estimate.tiers.PREMIUM.total")).doubleValue())
				.isEqualTo(((Number) read(real, "$.estimate.tiers.PREMIUM.total")).doubleValue());

		mvc.perform(jsonPost(t, "/api/v1/budget/preview", preview.replace("2026-03-30", "2026-03-01")))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_DATES"));
		mvc.perform(jsonPost(t, "/api/v1/budget/preview", "{}")).andExpect(status().isBadRequest());
		mvc.perform(MockMvcRequestBuilders.post("/api/v1/budget/preview").contentType(MediaType.APPLICATION_JSON)
				.content(preview)).andExpect(status().isUnauthorized());
	}

	@Test
	void estimateReportsTheHighestAffordableTierForTheCap() throws Exception {
		String t = registerUser();
		long trip = createTrip(t, tripJson("\"totalBudgetCap\":200000"));
		mvc.perform(jsonPost(t, "/api/v1/trips/" + trip + "/budget/estimate", "")).andExpect(status().isOk())
				.andExpect(jsonPath("$.highestAffordableTier").value("PREMIUM"));
		long poor = createTrip(t, tripJson("\"totalBudgetCap\":10"));
		mvc.perform(jsonPost(t, "/api/v1/trips/" + poor + "/budget/estimate", "{}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.highestAffordableTier").doesNotExist());
	}

	@Test
	void budgetItemsCanBeAddedAndUpdatedAndAmountsAreValidated() throws Exception {
		String t = registerUser();
		long trip = createTrip(t, tripJson("\"totalBudgetCap\":1000"));
		String base = "/api/v1/trips/" + trip + "/budget";

		MvcResult item = mvc.perform(jsonPost(t, base + "/items",
				"{\"category\":\"FOOD\",\"plannedAmount\":250.50,\"notes\":\"markets\"}")).andExpect(status().isCreated())
				.andExpect(jsonPath("$.actualAmount").value(0.0)).andReturn();
		long id = ((Number) read(item, "$.id")).longValue();
		mvc.perform(jsonPatch(t, base + "/items/" + id, "{\"actualAmount\":80.25}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.actualAmount").value(80.25)).andExpect(jsonPath("$.plannedAmount").value(250.5));
		mvc.perform(jsonGet(t, base)).andExpect(jsonPath("$.totalActual").value(80.25))
				.andExpect(jsonPath("$.remainingCap").value(919.75)).andExpect(jsonPath("$.plannedExceedsCap").value(false));

		mvc.perform(jsonPost(t, base + "/items", "{\"category\":\"FOOD\",\"plannedAmount\":-1}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.details.fields.plannedAmount").exists());
		mvc.perform(jsonPost(t, base + "/items", "{\"category\":\"FOOD\",\"plannedAmount\":1.234}"))
				.andExpect(status().isBadRequest());
		mvc.perform(jsonPost(t, base + "/items", "{\"category\":\"SOUVENIRS\",\"plannedAmount\":5}"))
				.andExpect(status().isBadRequest());
		mvc.perform(jsonPatch(t, base + "/items/9999", "{\"plannedAmount\":5}")).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("BUDGET_ITEM_NOT_FOUND"));
	}

	@Test
	void taskStatusRulesAreEnforcedByTheServer() throws Exception {
		String t = registerUser();
		long trip = createTrip(t, tripJson(""));
		String base = "/api/v1/trips/" + trip + "/tasks";
		long first = createTask(t, trip, "First", "2026-03-10", 1, "0", true);
		long second = createTask(t, trip, "Second", "2026-03-12", 1, "0", true);
		long extra = createTask(t, trip, "Extra", "2026-03-12", 1, "0", false);
		mvc.perform(jsonPost(t, base + "/dependencies",
				"{\"prerequisiteTaskId\":" + first + ",\"dependentTaskId\":" + second + "}")).andExpect(status().isCreated());
		// duplicate edge
		mvc.perform(jsonPost(t, base + "/dependencies",
				"{\"prerequisiteTaskId\":" + first + ",\"dependentTaskId\":" + second + "}")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("DEPENDENCY_EXISTS"));

		// derived statuses cannot be set
		mvc.perform(jsonPatch(t, base + "/" + first, "{\"status\":\"BLOCKED\"}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_STATUS"));
		mvc.perform(jsonPatch(t, base + "/" + first, "{\"status\":\"OVERDUE\"}")).andExpect(status().isBadRequest());

		// cannot complete a task whose mandatory prerequisite is open
		mvc.perform(jsonPatch(t, base + "/" + second, "{\"status\":\"COMPLETED\"}")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PREREQUISITES_INCOMPLETE"))
				.andExpect(jsonPath("$.details.blockingPrerequisiteIds[0]").value(first));

		// mandatory tasks cannot be skipped, optional ones can
		mvc.perform(jsonPatch(t, base + "/" + first, "{\"status\":\"SKIPPED\"}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MANDATORY_TASK_CANNOT_BE_SKIPPED"));
		mvc.perform(jsonPatch(t, base + "/" + extra, "{\"status\":\"SKIPPED\"}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SKIPPED"));

		// completing in order works and stamps completedAt
		mvc.perform(jsonPatch(t, base + "/" + first, "{\"status\":\"COMPLETED\",\"verificationReference\":\"PNR-1\"}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.completedAt").isNotEmpty());
		mvc.perform(jsonPatch(t, base + "/" + second,
				"{\"status\":\"COMPLETED\",\"verificationReference\":\"PNR-2\",\"estimatedCost\":42.5,\"deadline\":\"2026-03-14\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.estimatedCost").value(42.5))
				.andExpect(jsonPath("$.deadline").value("2026-03-14")).andExpect(jsonPath("$.effectiveStatus").value("COMPLETED"));

		// reopening clears completedAt
		mvc.perform(jsonPatch(t, base + "/" + first, "{\"status\":\"IN_PROGRESS\"}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.completedAt").doesNotExist());

		mvc.perform(jsonPost(t, base, "{\"title\":\"\",\"taskType\":\"G\",\"priority\":\"LOW\",\"deadline\":\"2026-03-10\","
				+ "\"estimatedLeadDays\":-1}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.details.fields.title").exists())
				.andExpect(jsonPath("$.details.fields.estimatedLeadDays").exists());
	}

	@Test
	void pastDeadlinesAreReportedAsOverdueAndDeletingATaskRemovesItsDependencies() throws Exception {
		String t = registerUser();
		long trip = createTrip(t, tripJson(""));
		String base = "/api/v1/trips/" + trip + "/tasks";
		long late = createTask(t, trip, "Late", "2026-02-20", 1, "0", true);
		long next = createTask(t, trip, "Next", "2026-03-20", 1, "0", true);
		MvcResult dep = mvc.perform(jsonPost(t, base + "/dependencies",
				"{\"prerequisiteTaskId\":" + late + ",\"dependentTaskId\":" + next + "}")).andReturn();
		long depId = ((Number) read(dep, "$.id")).longValue();

		mvc.perform(jsonGet(t, base)).andExpect(jsonPath("$.tasks[0].effectiveStatus").value("OVERDUE"))
				.andExpect(jsonPath("$.tasks[1].effectiveStatus").value("BLOCKED"));

		mvc.perform(jsonDelete(t, base + "/" + late)).andExpect(status().isNoContent());
		mvc.perform(jsonGet(t, base)).andExpect(jsonPath("$.tasks.length()").value(1))
				.andExpect(jsonPath("$.dependencies.length()").value(0))
				.andExpect(jsonPath("$.tasks[0].effectiveStatus").value("PENDING"));
		mvc.perform(jsonDelete(t, base + "/dependencies/" + depId)).andExpect(status().isNotFound());
	}

	@Test
	void dependenciesCanBeRemoved() throws Exception {
		String t = registerUser();
		long trip = createTrip(t, tripJson(""));
		String base = "/api/v1/trips/" + trip + "/tasks";
		long a = createTask(t, trip, "A", "2026-03-10", 1, "0", true);
		long b = createTask(t, trip, "B", "2026-03-12", 1, "0", true);
		MvcResult dep = mvc.perform(jsonPost(t, base + "/dependencies",
				"{\"prerequisiteTaskId\":" + a + ",\"dependentTaskId\":" + b + "}")).andReturn();
		long depId = ((Number) read(dep, "$.id")).longValue();
		mvc.perform(jsonDelete(t, base + "/dependencies/" + depId)).andExpect(status().isNoContent());
		// the opposite edge is now legal
		mvc.perform(jsonPost(t, base + "/dependencies",
				"{\"prerequisiteTaskId\":" + b + ",\"dependentTaskId\":" + a + "}")).andExpect(status().isCreated());
	}

	@Test
	void profileAndPreferencesRoundTripAndAreValidated() throws Exception {
		String t = registerUser();
		mvc.perform(jsonPut(t, "/api/v1/users/me",
				"{\"fullName\":\"  Grace Hopper \",\"travelPreferences\":{\"pace\":\"slow\",\"interests\":[\"food\",\"trains\"]}}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.fullName").value("Grace Hopper"))
				.andExpect(jsonPath("$.travelPreferences.pace").value("slow"));
		mvc.perform(jsonGet(t, "/api/v1/users/me")).andExpect(jsonPath("$.travelPreferences.interests[1]").value("trains"))
				.andExpect(jsonPath("$.passwordHash").doesNotExist());

		mvc.perform(jsonPut(t, "/api/v1/users/me", "{\"fullName\":\"X\",\"travelPreferences\":[1,2]}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PREFERENCES"));
		mvc.perform(jsonPut(t, "/api/v1/users/me", "{\"fullName\":\" \"}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.details.fields.fullName").exists());
		String huge = "x".repeat(4100);
		mvc.perform(jsonPut(t, "/api/v1/users/me", "{\"fullName\":\"X\",\"travelPreferences\":{\"k\":\"" + huge + "\"}}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_PREFERENCES"));

		// omitting preferences clears them
		mvc.perform(jsonPut(t, "/api/v1/users/me", "{\"fullName\":\"Grace\"}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.travelPreferences").doesNotExist());
	}

	@Test
	void tripStatusAndPostTripFeedbackRules() throws Exception {
		String t = registerUser();
		long trip = createTrip(t, tripJson(""));
		String base = "/api/v1/trips/" + trip;
		String review = "{\"readinessAccuracyRating\":4,\"usefulnessRating\":5,\"comments\":\"Caught the visa problem early\"}";

		mvc.perform(jsonGet(t, base + "/feedback")).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("FEEDBACK_NOT_FOUND"));
		mvc.perform(jsonPost(t, base + "/feedback", review)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("TRIP_NOT_COMPLETED"));

		mvc.perform(jsonPatch(t, base + "/status", "{\"status\":\"COMPLETED\"}")).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("COMPLETED"));
		mvc.perform(jsonPatch(t, base + "/status", "{\"status\":\"PLANNING\"}")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
		mvc.perform(jsonPatch(t, base + "/status", "{\"status\":\"BOGUS\"}")).andExpect(status().isBadRequest());

		mvc.perform(jsonPost(t, base + "/feedback", "{\"readinessAccuracyRating\":6,\"usefulnessRating\":0}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.details.fields.readinessAccuracyRating").exists())
				.andExpect(jsonPath("$.details.fields.usefulnessRating").exists());
		mvc.perform(jsonPost(t, base + "/feedback", review)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.readinessAccuracyRating").value(4));
		mvc.perform(jsonPost(t, base + "/feedback", review)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("FEEDBACK_EXISTS"));
		mvc.perform(jsonGet(t, base + "/feedback")).andExpect(status().isOk())
				.andExpect(jsonPath("$.comments").value("Caught the visa problem early"));
	}

	@Test
	void alertsAreNotSentWhenNothingNeedsAttention() throws Exception {
		String t = registerUser();
		long trip = createTrip(t, tripJson(""));
		createTask(t, trip, "Easy", "2026-03-22", 1, "0", true);
		mvc.perform(jsonPost(t, "/api/v1/trips/" + trip + "/notifications/dispatch-alerts", ""))
				.andExpect(status().isOk()).andExpect(jsonPath("$.alertCount").value(0))
				.andExpect(jsonPath("$.notification").doesNotExist());
		mvc.perform(jsonGet(t, "/api/v1/notifications")).andExpect(jsonPath("$.length()").value(0));
	}
}
