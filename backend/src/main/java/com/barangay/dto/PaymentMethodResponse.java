package com.barangay.dto;

/**
 * A payment channel the barangay accepts (FR3.2).
 * {@code requiresReference} is false for cash, which is confirmed in person at the barangay hall.
 */
public record PaymentMethodResponse(
        String code,
        String name,
        String accountName,
        String accountNumber,
        String instructions,
        boolean requiresReference) {
}
