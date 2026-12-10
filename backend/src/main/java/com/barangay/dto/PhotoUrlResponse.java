package com.barangay.dto;

import java.time.Instant;

/** Signed, short-lived URL that the browser can use to display a private photo. */
public record PhotoUrlResponse(String url, Instant expiresAt) {
}
