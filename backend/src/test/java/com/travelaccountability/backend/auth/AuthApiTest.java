package com.travelaccountability.backend.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.travelaccountability.backend.testsupport.ApiTestBase;
import com.travelaccountability.backend.user.UserRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

class AuthApiTest extends ApiTestBase {

	@Autowired UserRepository users;

	private String registerBody(String email, String password) {
		return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"fullName\":\"Ada Lovelace\"}";
	}

	@Test
	void registerThenLoginReturnValidJwtAndProfileWithoutSecrets() throws Exception {
		String email = uniqueEmail();
		MvcResult reg = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(registerBody(email, "correct-horse-battery")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.tokenType").value("Bearer"))
				.andExpect(jsonPath("$.user.email").value(email))
				.andExpect(jsonPath("$.user.passwordHash").doesNotExist())
				.andExpect(jsonPath("$.user.password").doesNotExist()).andReturn();
		assertThat(reg.getResponse().getContentAsString()).doesNotContain("$2a$").doesNotContain("correct-horse");

		MvcResult login = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email.toUpperCase() + "\",\"password\":\"correct-horse-battery\"}"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty()).andReturn();

		String token = read(login, "$.token");
		mvc.perform(jsonGet(token, "/api/v1/users/me")).andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value(email));
	}

	@Test
	void passwordIsStoredAsBCryptHash() throws Exception {
		String email = uniqueEmail();
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(registerBody(email, "another-long-password"))).andExpect(status().isCreated());

		String hash = users.findByEmail(email).orElseThrow().getPasswordHash();
		assertThat(hash).startsWith("$2").hasSize(60).doesNotContain("another-long-password");
	}

	@Test
	void wrongPasswordAndUnknownEmailGiveTheSameGenericError() throws Exception {
		String email = uniqueEmail();
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(registerBody(email, "correct-horse-battery"))).andExpect(status().isCreated());

		MvcResult wrong = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"not-the-password\"}"))
				.andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
				.andReturn();
		MvcResult unknown = mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"nobody-" + email + "\",\"password\":\"not-the-password\"}"))
				.andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
				.andReturn();

		assertThat((String) read(wrong, "$.message")).isEqualTo(read(unknown, "$.message"));
	}

	@Test
	void duplicateEmailIsRejectedCaseInsensitively() throws Exception {
		String email = uniqueEmail();
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(registerBody(email, "correct-horse-battery"))).andExpect(status().isCreated());
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(registerBody(email.toUpperCase(), "correct-horse-battery")))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
	}

	@Test
	void registrationInputIsValidated() throws Exception {
		mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"not-an-email\",\"password\":\"short\",\"fullName\":\"\"}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
				.andExpect(jsonPath("$.details.fields.email").exists())
				.andExpect(jsonPath("$.details.fields.password").exists())
				.andExpect(jsonPath("$.details.fields.fullName").exists())
				.andExpect(jsonPath("$.timestamp").exists()).andExpect(jsonPath("$.status").value(400));
	}

	@Test
	void unauthenticatedAccessToProtectedRoutesIs401WithTheErrorEnvelope() throws Exception {
		mvc.perform(get("/api/v1/trips")).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED")).andExpect(jsonPath("$.status").value(401));
		mvc.perform(get("/api/v1/users/me")).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/v1/notifications")).andExpect(status().isUnauthorized());
	}

	@Test
	void garbageExpiredAndForeignSignedTokensAreRejected() throws Exception {
		mvc.perform(jsonGet("not.a.jwt", "/api/v1/trips")).andExpect(status().isUnauthorized());

		String foreignKey = "a-completely-different-secret-key-0123456789";
		String forged = Jwts.builder().issuer("travel-accountability").subject("1")
				.expiration(new Date(System.currentTimeMillis() + 60_000))
				.signWith(Keys.hmacShaKeyFor(foreignKey.getBytes(StandardCharsets.UTF_8))).compact();
		mvc.perform(jsonGet(forged, "/api/v1/trips")).andExpect(status().isUnauthorized());

		String unsigned = Jwts.builder().issuer("travel-accountability").subject("1").compact();
		mvc.perform(jsonGet(unsigned, "/api/v1/trips")).andExpect(status().isUnauthorized());

		String own = Jwts.builder().issuer("travel-accountability").subject("1")
				.expiration(new Date(0))
				.signWith(Keys.hmacShaKeyFor(TEST_ONLY_JWT_SECRET.getBytes(StandardCharsets.UTF_8))).compact();
		mvc.perform(jsonGet(own, "/api/v1/trips")).andExpect(status().isUnauthorized());
	}

	@Test
	void corsAllowsOnlyConfiguredOrigins() throws Exception {
		mvc.perform(options("/api/v1/trips").header("Origin", "http://localhost:5173")
				.header("Access-Control-Request-Method", "GET").header("Access-Control-Request-Headers", "authorization"))
				.andExpect(status().isOk())
				.andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
		mvc.perform(options("/api/v1/trips").header("Origin", "https://evil.example")
				.header("Access-Control-Request-Method", "GET")).andExpect(status().isForbidden());
	}
}
