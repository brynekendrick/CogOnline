package com.barangay.security;

import com.barangay.model.User;
import com.barangay.repository.TokenRevocationRepository;
import com.barangay.repository.UserRepository;
import com.barangay.service.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Optional;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Validates the Bearer token on every request and, when valid, populates the
 * SecurityContext with the caller's role. Enforces token expiry, logout
 * revocation (jti) and password-change invalidation (token_valid_after).
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwt;
    private final UserRepository users;
    private final TokenRevocationRepository revocations;

    public JwtAuthenticationFilter(JwtService jwt,
                                   UserRepository users,
                                   TokenRevocationRepository revocations) {
        this.jwt = jwt;
        this.users = users;
        this.revocations = revocations;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            authenticate(header.substring(7).trim(), request);
        }
        chain.doFilter(request, response);
    }

    private void authenticate(String token, HttpServletRequest request) {
        try {
            Claims claims = jwt.parse(token);

            String jti = claims.getId();
            if (jti != null && revocations.isRevoked(jti)) {
                return; // logged out
            }

            long userId;
            try {
                userId = Long.parseLong(claims.getSubject());
            } catch (NumberFormatException e) {
                return;
            }

            Optional<User> found = users.findById(userId);
            if (found.isEmpty() || !found.get().active()) {
                return;
            }
            User user = found.get();

            // A password change/reset invalidates every token issued before it.
            if (JwtService.issuedAt(claims).isBefore(user.tokenValidAfter())) {
                return;
            }

            String role = user.role();
            AuthenticatedUser principal = new AuthenticatedUser(user.id(), user.username(), role);

            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase())));
            auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(auth);
        } catch (JwtException | IllegalArgumentException e) {
            SecurityContextHolder.clearContext();
        }
    }
}
