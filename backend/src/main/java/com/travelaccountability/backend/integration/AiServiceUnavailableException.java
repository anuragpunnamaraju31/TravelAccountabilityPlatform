package com.travelaccountability.backend.integration;

/**
 * The AI service could not provide a usable answer (connection refused, timeout, 4xx/5xx or an
 * invalid body). Mapped to HTTP 503 {@code AI_SERVICE_UNAVAILABLE}; deterministic features keep working.
 */
public class AiServiceUnavailableException extends RuntimeException {

	public AiServiceUnavailableException(String message) {
		super(message);
	}

	public AiServiceUnavailableException(String message, Throwable cause) {
		super(message, cause);
	}
}
