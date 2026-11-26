package com.travelaccountability.backend.security;

import com.travelaccountability.backend.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** The only way services learn who is calling: always from the SecurityContext, never from request input. */
public final class CurrentUser {

	private CurrentUser() {
	}

	public static AuthenticatedUser get() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || !(auth.getPrincipal() instanceof AuthenticatedUser user)) {
			throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication required.");
		}
		return user;
	}

	public static long id() {
		return get().id();
	}
}
