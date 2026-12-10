package com.barangay.dto;

import java.time.Instant;

/** Returned after a successful photo change so the UI can show it immediately. */
public record PhotoUploadResponse(UserResponse user, String url, Instant expiresAt) {
}
