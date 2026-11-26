package com.travelaccountability.backend.preference;

import com.travelaccountability.backend.common.ApiException;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Validates and converts the free-form travel preferences document. It is stored as text and never
 * interpreted by the deterministic engines; only its shape (a bounded JSON object) is enforced.
 */
@Service
public class TravelPreferencesService {

	static final int MAX_LENGTH = 4000;

	private final ObjectMapper mapper;

	public TravelPreferencesService(ObjectMapper mapper) {
		this.mapper = mapper;
	}

	/** @return the JSON text to persist, or null when there are no preferences */
	public String toStorage(JsonNode preferences) {
		if (preferences == null || preferences.isNull()) {
			return null;
		}
		if (!preferences.isObject()) {
			throw ApiException.badRequest("INVALID_PREFERENCES", "travelPreferences must be a JSON object.");
		}
		String text = mapper.writeValueAsString(preferences);
		if (text.length() > MAX_LENGTH) {
			throw ApiException.badRequest("INVALID_PREFERENCES",
					"travelPreferences must be at most " + MAX_LENGTH + " characters.");
		}
		return text;
	}

	public JsonNode fromStorage(String stored) {
		if (stored == null || stored.isBlank()) {
			return null;
		}
		try {
			return mapper.readTree(stored);
		} catch (RuntimeException e) {
			return null; // corrupt legacy value: treat as absent rather than failing the profile
		}
	}
}
