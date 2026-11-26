package com.travelaccountability.backend;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.travelaccountability.backend.testsupport.ApiTestBase;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

class BackendApplicationTests extends ApiTestBase {

	@Test
	void healthEndpointIsPublicAndReportsUp() throws Exception {
		mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
	}

	@Test
	void otherActuatorEndpointsAreNotReachableEvenWhenAuthenticated() throws Exception {
		String token = registerUser();
		mvc.perform(jsonGet(token, "/actuator/env")).andExpect(status().isNotFound());
		mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
	}

	@Test
	void migrationsArePresent() {
		for (String v : new String[] { "V1__baseline.sql", "V2__core_domain_schema.sql",
				"V3__security_notifications_feedback.sql" }) {
			assertThat(new ClassPathResource("db/migration/" + v).exists()).as(v).isTrue();
		}
	}
}
