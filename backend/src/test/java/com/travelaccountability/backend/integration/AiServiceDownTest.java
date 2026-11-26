package com.travelaccountability.backend.integration;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.travelaccountability.backend.testsupport.ApiTestBase;
import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/** FastAPI is not running at all: connection refused. */
class AiServiceDownTest extends ApiTestBase {

	@DynamicPropertySource
	static void aiProperties(DynamicPropertyRegistry registry) throws IOException {
		String url = FakeAiServer.closedPortUrl();
		registry.add("app.ai.service-url", () -> url);
	}

	@Test
	void everyAiEndpointDegradesCleanlyWhenTheServiceIsDown() throws Exception {
		String token = registerUser();
		long trip = createTrip(token, tripJson(""));
		createTask(token, trip, "Renew passport", "2026-03-20", 21, "120", true);

		mvc.perform(jsonPost(token, "/api/v1/ai/recommend-destinations", "{\"query\":\"beach\"}"))
				.andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AI_SERVICE_UNAVAILABLE"))
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("127.0.0.1"))));
		mvc.perform(jsonPost(token, "/api/v1/ai/ask", "{\"question\":\"When to buy insurance?\"}"))
				.andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("AI_SERVICE_UNAVAILABLE"));

		mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/ai/explain-readiness")).andExpect(status().isOk())
				.andExpect(jsonPath("$.source").value("DETERMINISTIC_FALLBACK"))
				.andExpect(jsonPath("$.aiAvailable").value(false));

		// the deterministic core is unaffected
		mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/accountability/readiness")).andExpect(status().isOk());
		mvc.perform(jsonGet(token, "/api/v1/trips/" + trip + "/accountability/recovery")).andExpect(status().isOk());
	}
}
