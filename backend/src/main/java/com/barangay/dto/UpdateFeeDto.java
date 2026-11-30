package com.barangay.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record UpdateFeeDto(
        @NotNull(message = "Enter a fee (use 0 for free)")
        @DecimalMin(value = "0.00", message = "Fee cannot be negative") BigDecimal fee) {
}
