package com.travelaccountability.backend.common;

import java.util.Map;
import org.springframework.http.HttpStatus;

/** Expected, client-facing failure. Carries the HTTP status and a stable machine-readable code. */
public class ApiException extends RuntimeException {

	private final HttpStatus status;
	private final String code;
	private final Map<String, Object> details;

	public ApiException(HttpStatus status, String code, String message, Map<String, Object> details) {
		super(message);
		this.status = status;
		this.code = code;
		this.details = details == null ? Map.of() : Map.copyOf(details);
	}

	public ApiException(HttpStatus status, String code, String message) {
		this(status, code, message, Map.of());
	}

	public static ApiException notFound(String code, String message) {
		return new ApiException(HttpStatus.NOT_FOUND, code, message);
	}

	public static ApiException conflict(String code, String message) {
		return new ApiException(HttpStatus.CONFLICT, code, message);
	}

	public static ApiException badRequest(String code, String message) {
		return new ApiException(HttpStatus.BAD_REQUEST, code, message);
	}

	public HttpStatus getStatus() { return status; }
	public String getCode() { return code; }
	public Map<String, Object> getDetails() { return details; }
}
