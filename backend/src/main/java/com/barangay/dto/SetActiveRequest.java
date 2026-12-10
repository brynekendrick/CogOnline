package com.barangay.dto;

import jakarta.validation.constraints.NotNull;

public record SetActiveRequest(
        @NotNull(message = "Active flag is required") Boolean active) {
}
