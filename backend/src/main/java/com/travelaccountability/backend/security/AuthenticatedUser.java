package com.travelaccountability.backend.security;

/** Principal placed in the SecurityContext after a valid JWT is presented. */
public record AuthenticatedUser(long id, String email) {
}
