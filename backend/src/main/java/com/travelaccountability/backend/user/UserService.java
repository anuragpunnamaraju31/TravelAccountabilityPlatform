package com.travelaccountability.backend.user;

import com.travelaccountability.backend.common.ApiException;
import com.travelaccountability.backend.preference.TravelPreferencesService;
import com.travelaccountability.backend.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

	private final UserRepository users;
	private final TravelPreferencesService preferences;

	public UserService(UserRepository users, TravelPreferencesService preferences) {
		this.users = users;
		this.preferences = preferences;
	}

	@Transactional(readOnly = true)
	public UserProfileResponse me() {
		return toResponse(load());
	}

	@Transactional
	public UserProfileResponse update(UpdateProfileRequest request) {
		User user = load();
		String stored = preferences.toStorage(request.travelPreferences());
		user.setFullName(request.fullName().trim());
		user.setTravelPreferencesJson(stored);
		return toResponse(users.save(user));
	}

	public UserProfileResponse toResponse(User u) {
		return new UserProfileResponse(u.getId(), u.getEmail(), u.getFullName(),
				preferences.fromStorage(u.getTravelPreferencesJson()), u.getCreatedAt());
	}

	private User load() {
		return users.findById(CurrentUser.id())
				.orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "User not found."));
	}
}
