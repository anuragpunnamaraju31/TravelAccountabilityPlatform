package com.travelaccountability.backend.user;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/me")
public class UserProfileController {

	private final UserService service;

	public UserProfileController(UserService service) {
		this.service = service;
	}

	@GetMapping
	public UserProfileResponse get() {
		return service.me();
	}

	@PutMapping
	public UserProfileResponse update(@Valid @RequestBody UpdateProfileRequest request) {
		return service.update(request);
	}
}
