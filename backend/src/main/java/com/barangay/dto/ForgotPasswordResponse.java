package com.barangay.dto;

import java.time.Instant;

/**
 * Confirms that identity verification succeeded and the code was dispatched.
 * Deliberately does NOT contain the reset token: it is delivered out-of-band
 * (ISS-03 fix). {@code delivery} reports where the code was sent.
 */
public record ForgotPasswordResponse(
        String message,
        String delivery,
        int expiresInMinutes,
        Instant expiresAt) {
}
