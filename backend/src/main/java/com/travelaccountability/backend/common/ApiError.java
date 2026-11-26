package com.travelaccountability.backend.common;

import java.time.Instant;
import java.util.Map;

/** The single JSON error envelope returned by every failing API call. */
public record ApiError(Instant timestamp, int status, String code, String message, Map<String, Object> details) {

	public static ApiError of(int status, String code, String message, Map<String, Object> details) {
		return new ApiError(Instant.now(), status, code, message, details == null ? Map.of() : details);
	}
}
