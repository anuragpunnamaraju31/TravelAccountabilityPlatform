package com.travelaccountability.backend.user;

import java.time.Instant;
import tools.jackson.databind.JsonNode;

/** Public view of a user. Never contains the password hash. */
public record UserProfileResponse(long id, String email, String fullName, JsonNode travelPreferences,
		Instant createdAt) {
}
