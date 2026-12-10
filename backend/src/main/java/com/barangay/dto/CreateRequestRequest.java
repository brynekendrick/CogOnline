package com.barangay.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateRequestRequest(
        @NotNull(message = "Choose a certificate type") Long typeId,
        @NotBlank(message = "Purpose is required")
        @Size(min = 5, max = 255, message = "Purpose must be between 5 and 255 characters")
        String purpose) {
}
