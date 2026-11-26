package com.travelaccountability.backend.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class JwtServiceTest {

	private static final String SECRET = "test-only-secret-never-use-outside-tests-0123456789";
	private static final Clock NOW = Clock.fixed(Instant.parse("2026-03-01T09:00:00Z"), ZoneOffset.UTC);

	@Test
	void roundTripsIdentity() {
		JwtService jwt = new JwtService(SECRET, 60, NOW);
		AuthenticatedUser user = jwt.parse(jwt.issue(42, "a@example.test")).orElseThrow();
		assertThat(user).isEqualTo(new AuthenticatedUser(42, "a@example.test"));
	}

	@Test
	void tokensExpire() {
		String token = new JwtService(SECRET, 5, NOW).issue(1, "a@example.test");
		Clock later = Clock.fixed(NOW.instant().plusSeconds(5 * 60 + 1), ZoneOffset.UTC);
		assertThat(new JwtService(SECRET, 5, later).parse(token)).isEmpty();
		Clock justBefore = Clock.fixed(NOW.instant().plusSeconds(5 * 60 - 1), ZoneOffset.UTC);
		assertThat(new JwtService(SECRET, 5, justBefore).parse(token)).isPresent();
	}

	@Test
	void tamperedAndForeignTokensAreRejected() {
		JwtService jwt = new JwtService(SECRET, 60, NOW);
		String token = jwt.issue(1, "a@example.test");
		String tampered = token.substring(0, token.length() - 2) + (token.endsWith("AA") ? "BB" : "AA");
		assertThat(jwt.parse(tampered)).isEmpty();
		assertThat(new JwtService("another-secret-another-secret-another-secret", 60, NOW).parse(token)).isEmpty();
		assertThat(jwt.parse("")).isEmpty();
	}

	@Test
	void refusesWeakOrMissingSecretsAndLifetimes() {
		assertThatThrownBy(() -> new JwtService("too-short", 60, NOW)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> new JwtService(null, 60, NOW)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> new JwtService(SECRET, 0, NOW)).isInstanceOf(IllegalStateException.class);
	}

	@Test
	void applicationFailsFastWhenJwtSecretIsNotConfigured() {
		try (var ctx = new org.springframework.context.annotation.AnnotationConfigApplicationContext()) {
			ctx.registerBean(Clock.class, () -> NOW);
			ctx.registerBean(JwtService.class);
			ctx.getEnvironment().getPropertySources().addFirst(
					new org.springframework.core.env.MapPropertySource("t", java.util.Map.of("app.jwt.expiration-minutes", "60")));
			ctx.getBeanFactory().addEmbeddedValueResolver(ctx.getEnvironment()::resolveRequiredPlaceholders);
			assertThatThrownBy(ctx::refresh).hasRootCauseMessage("Could not resolve placeholder 'app.jwt.secret' in value \"${app.jwt.secret}\"");
		}
	}

	@Test
	void corsConfigurationRejectsWildcardOrigins() {
		SecurityConfig config = new SecurityConfig();
		assertThatThrownBy(() -> config.corsConfigurationSource("*")).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> config.corsConfigurationSource("http://a.example, https://*.example"))
				.isInstanceOf(IllegalStateException.class);
		assertThat(config.corsConfigurationSource("http://a.example, http://b.example")).isNotNull();
	}
}
