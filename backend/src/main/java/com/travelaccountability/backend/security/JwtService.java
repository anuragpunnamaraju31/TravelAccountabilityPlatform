package com.travelaccountability.backend.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Issues and validates short-lived HS256 access tokens. The key comes from configuration only. */
@Service
public class JwtService {

	static final int MIN_SECRET_BYTES = 32;
	private static final String ISSUER = "travel-accountability";

	private final SecretKey key;
	private final Duration lifetime;
	private final Clock clock;

	public JwtService(@Value("${app.jwt.secret}") String secret,
			@Value("${app.jwt.expiration-minutes}") long expirationMinutes, Clock clock) {
		if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
			throw new IllegalStateException(
					"JWT_SECRET must be set and at least " + MIN_SECRET_BYTES + " bytes long");
		}
		if (expirationMinutes < 1) {
			throw new IllegalStateException("JWT expiration must be at least 1 minute");
		}
		this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
		this.lifetime = Duration.ofMinutes(expirationMinutes);
		this.clock = clock;
	}

	public String issue(long userId, String email) {
		Instant now = clock.instant();
		return Jwts.builder().issuer(ISSUER).subject(Long.toString(userId)).claim("email", email)
				.issuedAt(Date.from(now)).expiration(Date.from(now.plus(lifetime))).signWith(key).compact();
	}

	public long expiresInSeconds() {
		return lifetime.toSeconds();
	}

	/** Empty for any invalid, expired, tampered or foreign token. */
	public Optional<AuthenticatedUser> parse(String token) {
		try {
			Claims c = Jwts.parser().verifyWith(key).requireIssuer(ISSUER).clock(() -> Date.from(clock.instant()))
					.build().parseSignedClaims(token).getPayload();
			return Optional.of(new AuthenticatedUser(Long.parseLong(c.getSubject()), c.get("email", String.class)));
		} catch (JwtException | IllegalArgumentException e) {
			return Optional.empty();
		}
	}
}
