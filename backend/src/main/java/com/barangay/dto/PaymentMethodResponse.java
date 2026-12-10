package com.barangay.dto;

/**
 * One way a resident can pay a certificate fee. {@code requiresReference} tells the
 * UI to ask for a receipt/reference number (e-wallet) instead of cash at the hall.
 */
public record PaymentMethodResponse(
        String code,
        String name,
        boolean requiresReference,
        String accountName,
        String accountNumber,
        String instructions) {
}
