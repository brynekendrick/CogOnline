package com.barangay.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateRequestDto(
        @NotNull(message = "Choose a certificate type") Long typeId,
        @NotBlank(message = "Enter the purpose of the request")
        @Size(min = 5, max = 255, message = "Purpose must be 5 to 255 characters") String purpose) {
}
