package com.barangay.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateStatusRequest(
        @NotBlank(message = "Status is required") String status,
        @Size(max = 500, message = "Remarks must be 500 characters or fewer") String remarks) {
}
