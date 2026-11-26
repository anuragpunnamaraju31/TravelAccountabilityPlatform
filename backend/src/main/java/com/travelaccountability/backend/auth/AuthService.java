package com.travelaccountability.backend.auth;

import com.travelaccountability.backend.auth.AuthDtos.AuthResponse;
import com.travelaccountability.backend.auth.AuthDtos.LoginRequest;
import com.travelaccountability.backend.auth.AuthDtos.RegisterRequest;
import com.travelaccountability.backend.common.ApiException;
import com.travelaccountability.backend.security.JwtService;
import com.travelaccountability.backend.user.User;
import com.travelaccountability.backend.user.UserRepository;
import com.travelaccountability.backend.user.UserService;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

	private final UserRepository users;
	private final PasswordEncoder encoder;
	private final JwtService jwt;
	private final UserService userService;
	/** Verified against when the e-mail is unknown, so response time does not reveal which e-mails exist. */
	private final String dummyHash;

	public AuthService(UserRepository users, PasswordEncoder encoder, JwtService jwt, UserService userService) {
		this.users = users;
		this.encoder = encoder;
		this.jwt = jwt;
		this.userService = userService;
		this.dummyHash = encoder.encode(UUID.randomUUID().toString());
	}

	@Transactional
	public AuthResponse register(RegisterRequest request) {
		String email = normalize(request.email());
		if (users.existsByEmail(email)) {
			throw ApiException.conflict("EMAIL_ALREADY_REGISTERED", "An account with this e-mail already exists.");
		}
		User user = users.save(new User(email, encoder.encode(request.password()), request.fullName().trim()));
		return respond(user);
	}

	@Transactional(readOnly = true)
	public AuthResponse login(LoginRequest request) {
		User user = users.findByEmail(normalize(request.email())).orElse(null);
		boolean ok = encoder.matches(request.password(), user == null ? dummyHash : user.getPasswordHash());
		if (user == null || !ok) {
			throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid e-mail or password.");
		}
		return respond(user);
	}

	private AuthResponse respond(User user) {
		return new AuthResponse(jwt.issue(user.getId(), user.getEmail()), "Bearer", jwt.expiresInSeconds(),
				userService.toResponse(user));
	}

	private static String normalize(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}
}
