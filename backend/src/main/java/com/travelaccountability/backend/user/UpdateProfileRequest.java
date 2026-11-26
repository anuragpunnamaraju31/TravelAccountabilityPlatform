package com.travelaccountability.backend.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import tools.jackson.databind.JsonNode;

/** Full replacement of the editable profile; omit {@code travelPreferences} to clear it. */
public record UpdateProfileRequest(@NotBlank @Size(max = 150) String fullName, JsonNode travelPreferences) {
}
