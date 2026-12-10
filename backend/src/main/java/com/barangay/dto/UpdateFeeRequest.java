package com.barangay.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

public record UpdateFeeRequest(
        @NotNull(message = "Fee is required")
        @DecimalMin(value = "0.00", message = "Fee cannot be negative")
        @DecimalMax(value = "100000.00", message = "Fee is unreasonably high")
        BigDecimal fee) {
}
