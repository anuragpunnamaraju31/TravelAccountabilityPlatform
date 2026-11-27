package com.travelaccountability.backend.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.travelaccountability.backend.integration.FakeAiServer.Reply;
import com.travelaccountability.backend.testsupport.ApiTestBase;
import java.io.IOException;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

/** AI endpoints through the full Spring stack, with a fake FastAPI answering. */
class AiEndpointsTest extends ApiTestBase {

	private static final FakeAiServer AI = start();

	private static FakeAiServer start() {
		try {
			return new FakeAiServer();
		}
		catch (IOException e) {
			throw new IllegalStateException(e);
		}
	}

	@DynamicPropertySource
	static void aiProperties(DynamicPropertyRegistry registry) {
		registry.add("app.ai.service-url", AI::url);
		registry.add("app.ai.internal-token", () -> "test-internal-token");
		registry.add("app.ai.read-timeout-ms", () -> "1000");
	}

	@AfterAll
	static void stop() {
		AI.close();
	}

	@BeforeEach
	void resetFake() {
		AI.reset();
	}

	@Test
	void aiEndpointsRequireAuthentication() throws Exception {
		mvc.perform(MockMvcRequestBuilders.post("/api/v1/ai/ask").contentType("application/json")
				.content("{\"question\":\"hello there\"}")).andExpect(status().isUnauthorized());
		mvc.perform(MockMvcRequestBuilders.get("/api/v1/trips/1/ai/explain-readiness"))
				.andExpect(status().isUnauthorized());
		assertThat(AI.received("/ai/rag/ask")).isNull();
	}

	@Test
	void recommendationsAreValidatedAndReturnedWithProfilePreferencesForwarded() throws Exception {
		String token = registerUser();
		mvc.perform(jsonPut(token, "/api/v1/users/me",
				"{\"fullName\":\"A\",\"travelPreferences\":{\"interests\":[\"food\"]}}")).andExpect(status().isOk());
		AI.reply("/ai/recommend", Reply.ok(FakeAiServer.RECOMMEND_OK));

		mvc.perform(jsonPost(token, "/api/v1/ai/recommend-destinations", "{\"query\":\"  peaceful trip  \"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.recommendations.length()").value(2))
				.andExpect(jsonPath("$.recommendations[0].destinationId").value("rishikesh"))
				.andExpect(jsonPath("$.recommendations[0].state").value("Uttarakhand"))
				.andExpect(jsonPath("$.recommendations[0].latitude").value(30.10833))
				.andExpect(jsonPath("$.recommendations[0].imageUrl").value("https://example.test/rishikesh.jpg"))
				.andExpect(jsonPath("$.recommendations[0].idealDurationDays[1]").value(4))
				.andExpect(jsonPath("$.recommendations[0].factors[0].contribution").value(40.0))
				.andExpect(jsonPath("$.context.budgetTier").value("MINIMUM"))
				.andExpect(jsonPath("$.unexpected_new_field").doesNotExist());

		var received = AI.received("/ai/recommend");
		assertThat(received.internalToken()).isEqualTo("test-internal-token");
		assertThat(received.body()).contains("\"query\":\"peaceful trip\"")
				.contains("\"preferences\":{\"interests\":[\"food\"]}");
	}

	@Test
	void askReturnsGroundedAnswersAndCitationsAndPassesRefusalsThrough() throws Exception {
		String token = registerUser();
		AI.reply("/ai/rag/ask", Reply.ok(FakeAiServer.ASK_OK));
		mvc.perform(jsonPost(token, "/api/v1/ai/ask", "{\"question\":\"When should I renew my passport?\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.grounded").value(true))
				.andExpect(jsonPath("$.sources[0].id").value("kb:01-visa#passport-first"))
				.andExpect(jsonPath("$.topSimilarity").value(0.42));

		AI.reply("/ai/rag/ask", Reply.ok(FakeAiServer.ASK_REFUSED));
		mvc.perform(jsonPost(token, "/api/v1/ai/ask", "{\"question\":\"What is Apple stock price?\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.refused").value(true))
				.andExpect(jsonPath("$.sources.length()").value(0));
	}

	@Test
	void inputIsValidatedBeforeAnythingIsSentToTheAiService() throws Exception {
		String token = registerUser();
		mvc.perform(jsonPost(token, "/api/v1/ai/ask", "{\"question\":\"  \"}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
		mvc.perform(jsonPost(token, "/api/v1/ai/ask", "{\"question\":\"" + "x".repeat(501) + "\"}"))
				.andExpect(status().isBadRequest());
		mvc.perform(jsonPost(token, "/api/v1/ai/recommend-destinations", "{}")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.details.fields.query").exists());
		assertThat(AI.received("/ai/rag/ask")).isNull();
		assertThat(AI.received("/ai/recommend")).isNull();
	}

	@Test
	void aiFailuresBecome503WithoutBreakingDeterministicEndpoints() throws Exception {
		String token = registerUser();
		AI.reply("/ai/recommend", new Reply(500, "{\"detail\":\"boom\"}", 0));
		AI.reply("/ai/rag/ask", new Reply(200, "garbage", 0));

		mvc.perform(jsonPost(token, "/api/v1/ai/recommend-destinations", "{\"query\":\"beach\"}"))
				.andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.status").value(503))
				.andExpect(jsonPath("$.code").value("AI_SERVICE_UNAVAILABLE"));
		mvc.perform(jsonPost(token, "/api/v1/ai/ask", "{\"question\":\"When to buy insurance?\"}"))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.code").value("AI_SERVICE_UNAVAILABLE"));

		long trip = createTrip(token, tripJson(""));
		mvc.perform(jsonGet(token, "/api/v1/trips/" + trip)).andExpect(status().isOk());
		mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/accountability/readiness"))
				.andExpect(status().isOk());
	}

	@Test
	void slowAiServiceIsCutOffByTheReadTimeout() throws Exception {
		String token = registerUser();
		AI.reply("/ai/rag/ask", new Reply(200, FakeAiServer.ASK_OK, 3000));
		long started = System.nanoTime();
		mvc.perform(jsonPost(token, "/api/v1/ai/ask", "{\"question\":\"When to buy insurance?\"}"))
				.andExpect(status().isServiceUnavailable());
		assertThat((System.nanoTime() - started) / 1_000_000).isLessThan(2500);
	}

	@Test
	void explainReadinessSendsTheDeterministicReportAndReturnsTheCoachingText() throws Exception {
		String token = registerUser();
		long trip = createTrip(token, tripJson(""));
		createTask(token, trip, "Renew passport", "2026-03-20", 21, "120", true);
		AI.reply("/ai/explain-readiness", Reply.ok(FakeAiServer.EXPLAIN_OK));

		MvcResult readiness = mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/accountability/readiness"))
				.andExpect(status().isOk()).andReturn();
		double score = ((Number) read(readiness, "$.report.score")).doubleValue();

		mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/ai/explain-readiness")).andExpect(status().isOk())
				.andExpect(jsonPath("$.source").value("AI_SERVICE")).andExpect(jsonPath("$.aiAvailable").value(true))
				.andExpect(jsonPath("$.explanation").value("Coach: focus on the passport first."))
				.andExpect(jsonPath("$.readinessScore").value(score))
				.andExpect(jsonPath("$.nextSteps[0]").value("Expedite passport renewal"));

		String sent = AI.received("/ai/explain-readiness").body();
		assertThat(sent).contains("\"critical_tasks\"", "Renew passport", "\"currency_code\":\"INR\"",
				"\"days_to_departure\":24");
		assertThat(sent).doesNotContain("test-internal-token").doesNotContain("@example.test");
	}

	@Test
	void explainReadinessFallsBackToTheDeterministicTemplateWhenAiFails() throws Exception {
		String token = registerUser();
		long trip = createTrip(token, tripJson(""));
		createTask(token, trip, "Renew passport", "2026-03-20", 21, "120", true);
		AI.reply("/ai/explain-readiness", new Reply(503, "{}", 0));

		mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/ai/explain-readiness")).andExpect(status().isOk())
				.andExpect(jsonPath("$.source").value("DETERMINISTIC_FALLBACK"))
				.andExpect(jsonPath("$.aiAvailable").value(false))
				.andExpect(jsonPath("$.explanation").value(org.hamcrest.Matchers.containsString("readiness score is")))
				.andExpect(jsonPath("$.keyRisks[0]").value(org.hamcrest.Matchers.containsString("Renew passport")))
				.andExpect(jsonPath("$.nextSteps.length()").value(org.hamcrest.Matchers.greaterThan(0)));
	}

	@Test
	void explainReadinessIsOwnershipCheckedBeforeAnythingIsSentToAi() throws Exception {
		String owner = registerUser();
		String intruder = registerUser();
		long trip = createTrip(owner, tripJson(""));
		AI.reply("/ai/explain-readiness", Reply.ok(FakeAiServer.EXPLAIN_OK));

		mvc.perform(jsonGet(intruder, "/api/v1/trips/" + trip + "/ai/explain-readiness"))
				.andExpect(status().isNotFound());
		mvc.perform(jsonGet(owner, "/api/v1/trips/999999/ai/explain-readiness")).andExpect(status().isNotFound());
		assertThat(AI.received("/ai/explain-readiness")).isNull();
	}

	@Test
	void aiAdviceNeverChangesAuthoritativeState() throws Exception {
		String token = registerUser();
		long trip = createTrip(token, tripJson("\"totalBudgetCap\":4000,\"generateBudget\":true"));
		long task = createTask(token, trip, "Renew passport", "2026-03-20", 21, "120", true);
		AI.reply("/ai/explain-readiness", Reply.ok(FakeAiServer.EXPLAIN_OK));

		String tasksBefore = mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/tasks")).andReturn()
				.getResponse().getContentAsString();
		String budgetBefore = mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/budget")).andReturn()
				.getResponse().getContentAsString();

		mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/ai/explain-readiness")).andExpect(status().isOk());

		assertThat(mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/tasks")).andReturn().getResponse()
				.getContentAsString()).isEqualTo(tasksBefore);
		assertThat(mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/budget")).andReturn().getResponse()
				.getContentAsString()).isEqualTo(budgetBefore);
		assertThat(task).isPositive();
	}
}
