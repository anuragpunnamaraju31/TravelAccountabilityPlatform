package com.travelaccountability.backend.security;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.travelaccountability.backend.testsupport.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;

/** Real filter chain with a tiny limit (the test clock is fixed, so the window never slides here). */
@TestPropertySource(properties = { "app.rate-limit.auth-requests-per-minute=5",
		"app.rate-limit.client-ip-header=X-Test-Client-Ip" })
class AuthRateLimitTest extends ApiTestBase {

	private static String login() {
		return "{\"email\":\"nobody@example.com\",\"password\":\"wrong-password-1\"}";
	}

	@Test
	void burstOnAuthEndpointsGets429WithApiErrorEnvelope() throws Exception {
		for (int i = 0; i < 5; i++) {
			mvc.perform(post("/api/v1/auth/login").header("X-Test-Client-Ip", "9.9.9.9")
					.contentType(MediaType.APPLICATION_JSON).content(login())).andExpect(status().isUnauthorized());
		}
		mvc.perform(post("/api/v1/auth/login").header("X-Test-Client-Ip", "9.9.9.9")
				.contentType(MediaType.APPLICATION_JSON).content(login()))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"))
				.andExpect(jsonPath("$.status").value(429))
				.andExpect(jsonPath("$.code").value("RATE_LIMITED"))
				.andExpect(jsonPath("$.details.retryAfterSeconds").isNumber());
		// register shares the same per-IP budget
		mvc.perform(post("/api/v1/auth/register").header("X-Test-Client-Ip", "9.9.9.9")
				.contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isTooManyRequests());
	}

	@Test
	void otherClientsAndOtherPathsAreNotThrottled() throws Exception {
		for (int i = 0; i < 6; i++) {
			mvc.perform(post("/api/v1/auth/login").header("X-Test-Client-Ip", "8.8.8.8")
					.contentType(MediaType.APPLICATION_JSON).content(login()));
		}
		mvc.perform(post("/api/v1/auth/login").header("X-Test-Client-Ip", "7.7.7.7")
				.contentType(MediaType.APPLICATION_JSON).content(login())).andExpect(status().isUnauthorized());
		for (int i = 0; i < 10; i++) { // non-auth paths never touch the limiter
			mvc.perform(get("/api/v1/trips").header("X-Test-Client-Ip", "8.8.8.8")).andExpect(status().isUnauthorized());
		}
	}
}
