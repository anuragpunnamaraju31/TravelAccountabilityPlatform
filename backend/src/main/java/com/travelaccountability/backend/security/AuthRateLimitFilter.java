package com.travelaccountability.backend.security;

import com.travelaccountability.backend.common.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Throttles {@code /api/v1/auth/**} per client IP (brute-force and credential-stuffing mitigation) and answers
 * 429 {@code RATE_LIMITED} in the standard {@link ApiError} envelope.
 *
 * <p>The client IP is the socket address unless {@code clientIpHeader} names a header set by a proxy you
 * control (for example {@code CF-Connecting-IP} behind Cloudflare). Never configure a header the client can
 * set directly, or the limit can be evaded by spoofing it.
 */
public class AuthRateLimitFilter extends OncePerRequestFilter {

	private static final String PREFIX = "/api/v1/auth/";

	private final SlidingWindowRateLimiter limiter;
	private final ObjectMapper mapper;
	private final String clientIpHeader;

	public AuthRateLimitFilter(SlidingWindowRateLimiter limiter, ObjectMapper mapper, String clientIpHeader) {
		this.limiter = limiter;
		this.mapper = mapper;
		this.clientIpHeader = clientIpHeader == null ? "" : clientIpHeader.trim();
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !request.getRequestURI().startsWith(PREFIX) || HttpMethod.OPTIONS.matches(request.getMethod());
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		SlidingWindowRateLimiter.Decision decision = limiter.tryAcquire(clientIp(request));
		if (decision.allowed()) {
			chain.doFilter(request, response);
			return;
		}
		long retryAfterSeconds = Math.max(1, (decision.retryAfterMillis() + 999) / 1000);
		response.setStatus(429);
		response.setHeader("Retry-After", Long.toString(retryAfterSeconds));
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.getWriter().write(mapper.writeValueAsString(ApiError.of(429, "RATE_LIMITED",
				"Too many requests. Try again in " + retryAfterSeconds + " seconds.",
				Map.of("retryAfterSeconds", retryAfterSeconds))));
	}

	private String clientIp(HttpServletRequest request) {
		if (!clientIpHeader.isEmpty()) {
			String value = request.getHeader(clientIpHeader);
			if (value != null && !value.isBlank()) {
				return value.split(",")[0].trim();
			}
		}
		return request.getRemoteAddr();
	}
}
