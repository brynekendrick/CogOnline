package com.barangay.security;

/** Principal placed in the SecurityContext by {@link JwtAuthenticationFilter}. */
public record AuthenticatedUser(long id, String username, String role) {

    public boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(role);
    }
}
