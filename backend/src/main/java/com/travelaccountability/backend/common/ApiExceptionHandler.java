package com.travelaccountability.backend.common;

import com.travelaccountability.backend.integration.AiServiceUnavailableException;
import com.travelaccountability.backend.task.DependencyCycleException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** Maps every exception to the {@link ApiError} envelope. Internal details are never leaked. */
@RestControllerAdvice
public class ApiExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

	@ExceptionHandler(ApiException.class)
	ResponseEntity<ApiError> handleApi(ApiException e) {
		return respond(e.getStatus(), e.getCode(), e.getMessage(), e.getDetails());
	}

	@ExceptionHandler(DependencyCycleException.class)
	ResponseEntity<ApiError> handleCycle(DependencyCycleException e) {
		return respond(HttpStatus.BAD_REQUEST, "DEPENDENCY_CYCLE",
				"This dependency would create a cycle between tasks.", Map.of("cycle", e.getCycle()));
	}

	@ExceptionHandler(AiServiceUnavailableException.class)
	ResponseEntity<ApiError> handleAiUnavailable(AiServiceUnavailableException e) {
		return respond(HttpStatus.SERVICE_UNAVAILABLE, "AI_SERVICE_UNAVAILABLE",
				"The AI assistant is temporarily unavailable. Core planning features are not affected.", null);
	}

	@ExceptionHandler(CurrencyMismatchException.class)
	ResponseEntity<ApiError> handleCurrency(CurrencyMismatchException e) {
		return respond(HttpStatus.BAD_REQUEST, "CURRENCY_MISMATCH", e.getMessage(), null);
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException e) {
		Map<String, Object> fields = new LinkedHashMap<>();
		e.getBindingResult().getFieldErrors().forEach(f -> fields.putIfAbsent(f.getField(), f.getDefaultMessage()));
		e.getBindingResult().getGlobalErrors()
				.forEach(g -> fields.putIfAbsent(g.getObjectName(), g.getDefaultMessage()));
		return respond(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "Request validation failed.",
				Map.of("fields", fields));
	}

	@ExceptionHandler({ HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class })
	ResponseEntity<ApiError> handleMalformed(Exception e) {
		return respond(HttpStatus.BAD_REQUEST, "MALFORMED_REQUEST", "The request could not be read.", null);
	}

	@ExceptionHandler(IllegalArgumentException.class)
	ResponseEntity<ApiError> handleIllegalArgument(IllegalArgumentException e) {
		return respond(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", e.getMessage(), null);
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	ResponseEntity<ApiError> handleIntegrity(DataIntegrityViolationException e) {
		log.warn("Data integrity violation: {}", e.getClass().getSimpleName());
		return respond(HttpStatus.CONFLICT, "CONFLICT", "The request conflicts with existing data.", null);
	}

	@ExceptionHandler(HttpRequestMethodNotSupportedException.class)
	ResponseEntity<ApiError> handleMethod(HttpRequestMethodNotSupportedException e) {
		return respond(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "HTTP method not supported here.", null);
	}

	@ExceptionHandler(HttpMediaTypeNotSupportedException.class)
	ResponseEntity<ApiError> handleMediaType(HttpMediaTypeNotSupportedException e) {
		return respond(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", "Use application/json.", null);
	}

	@ExceptionHandler(NoResourceFoundException.class)
	ResponseEntity<ApiError> handleNoResource(NoResourceFoundException e) {
		return respond(HttpStatus.NOT_FOUND, "NOT_FOUND", "Resource not found.", null);
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ApiError> handleUnexpected(Exception e) {
		log.error("Unexpected error", e);
		return respond(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "An unexpected error occurred.", null);
	}

	private static ResponseEntity<ApiError> respond(HttpStatus status, String code, String message,
			Map<String, Object> details) {
		return ResponseEntity.status(status).body(ApiError.of(status.value(), code, message, details));
	}
}
