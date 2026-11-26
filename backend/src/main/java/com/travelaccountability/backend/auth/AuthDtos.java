package com.travelaccountability.backend.auth;

import com.travelaccountability.backend.user.UserProfileResponse;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

	private AuthDtos() {
	}

	// bcrypt only uses the first 72 bytes, so longer passwords are rejected instead of silently truncated.
	public record RegisterRequest(@NotBlank @Email @Size(max = 255) String email,
			@NotBlank @Size(min = 8, max = 72) String password, @NotBlank @Size(max = 150) String fullName) {
	}

	public record LoginRequest(@NotBlank @Size(max = 255) String email, @NotBlank @Size(max = 72) String password) {
	}

	public record AuthResponse(String token, String tokenType, long expiresInSeconds, UserProfileResponse user) {
	}
}
