package com.barangay.dto;

import com.barangay.model.RequestStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UpdateStatusDto(
        @NotNull(message = "Choose a new status") RequestStatus status,
        @Size(max = 500, message = "Remarks must be 500 characters or fewer") String remarks) {
}
