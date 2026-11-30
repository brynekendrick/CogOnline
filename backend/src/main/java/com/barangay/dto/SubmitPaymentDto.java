package com.barangay.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SubmitPaymentDto(
        @NotBlank(message = "Choose a payment method") String method,
        @Size(max = 60, message = "Reference number must be 60 characters or fewer") String referenceNo) {
}
