package com.barangay.model;

import java.math.BigDecimal;

/** A certificate type the barangay can issue. Fees are editable by administrators. */
public record DocumentType(
        long id,
        String code,
        String name,
        String description,
        String requirements,
        BigDecimal fee,
        boolean active) {
}
