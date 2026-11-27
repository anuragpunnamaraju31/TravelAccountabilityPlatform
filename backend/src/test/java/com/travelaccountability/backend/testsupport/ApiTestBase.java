package com.travelaccountability.backend.testsupport;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Boots the full application (controllers, security, validation, services) with the JPA layer
 * replaced by in-memory repositories. The JWT secret below exists ONLY for tests.
 */
@SpringBootTest(properties = {
		"spring.autoconfigure.exclude="
				+ "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
				+ "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
				+ "org.springframework.boot.data.jpa.autoconfigure.JpaRepositoriesAutoConfiguration,"
				+ "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration",
		"app.jwt.secret=" + ApiTestBase.TEST_ONLY_JWT_SECRET,
		"app.rate-limit.auth-requests-per-minute=100000" })
@AutoConfigureMockMvc
@Import(InMemoryPersistenceConfig.class)
public abstract class ApiTestBase {

	public static final String TEST_ONLY_JWT_SECRET = "test-only-secret-never-use-outside-tests-0123456789";

	@Autowired protected MockMvc mvc;

	protected static String uniqueEmail() {
		return "user-" + UUID.randomUUID() + "@example.test";
	}

	/** Registers a fresh user and returns the bearer token. */
	protected String registerUser() throws Exception {
		MvcResult r = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content(
				"{\"email\":\"" + uniqueEmail() + "\",\"password\":\"correct-horse-battery\",\"fullName\":\"Test User\"}"))
				.andExpect(status().isCreated()).andReturn();
		return JsonPath.read(r.getResponse().getContentAsString(), "$.token");
	}

	protected MockHttpServletRequestBuilder authed(MockHttpServletRequestBuilder b, String token) {
		return b.header("Authorization", "Bearer " + token);
	}

	protected MockHttpServletRequestBuilder jsonPost(String token, String url, String body) {
		return authed(post(url), token).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	protected MockHttpServletRequestBuilder jsonPatch(String token, String url, String body) {
		return authed(patch(url), token).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	protected MockHttpServletRequestBuilder jsonPut(String token, String url, String body) {
		return authed(put(url), token).contentType(MediaType.APPLICATION_JSON).content(body);
	}

	protected MockHttpServletRequestBuilder jsonGet(String token, String url) {
		return authed(get(url), token);
	}

	protected MockHttpServletRequestBuilder jsonDelete(String token, String url) {
		return authed(delete(url), token);
	}

	protected <T> T read(MvcResult result, String path) throws Exception {
		return JsonPath.read(result.getResponse().getContentAsString(), path);
	}

	protected long createTrip(String token, String body) throws Exception {
		MvcResult r = mvc.perform(jsonPost(token, "/api/v1/trips", body)).andExpect(status().isCreated()).andReturn();
		return ((Number) read(r, "$.id")).longValue();
	}

	/**
	 * A trip departing 2026-03-25 (the fixed clock says today is 2026-03-01). Starter tasks are OFF so tests that
	 * build their own task graphs stay deterministic; use {@link #tripJsonWithStarterTasks} for the generated timeline.
	 */
	protected static String tripJson(String extra) {
		return tripJsonWithStarterTasks("\"autoGenerateTasks\":false" + (extra.isEmpty() ? "" : "," + extra));
	}

	protected static String tripJsonWithStarterTasks(String extra) {
		return "{\"title\":\"Lisbon\",\"destinationName\":\"Lisbon\",\"destinationCountry\":\"Portugal\","
				+ "\"startDate\":\"2026-03-25\",\"endDate\":\"2026-03-30\",\"travelerCount\":2,"
				+ "\"travelMode\":\"FLIGHT\",\"accommodationTier\":\"STANDARD\",\"budgetTier\":\"RECOMMENDED\""
				+ (extra.isEmpty() ? "" : "," + extra) + "}";
	}

	protected long createTask(String token, long tripId, String title, String deadline, int lead, String cost,
			boolean mandatory) throws Exception {
		MvcResult r = mvc.perform(jsonPost(token, "/api/v1/trips/" + tripId + "/tasks",
				"{\"title\":\"" + title + "\",\"taskType\":\"GENERAL\",\"priority\":\"HIGH\",\"deadline\":\"" + deadline
						+ "\",\"estimatedLeadDays\":" + lead + ",\"estimatedCost\":" + cost + ",\"mandatory\":"
						+ mandatory + "}")).andExpect(status().isCreated()).andReturn();
		return ((Number) read(r, "$.id")).longValue();
	}
}
