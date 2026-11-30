package com.barangay.model;

import java.math.BigDecimal;
import java.time.Instant;

/** A certificate request joined with its type and resident name. */
public record RequestRow(
        long id,
        long userId,
        long typeId,
        String referenceNo,
        String typeName,
        BigDecimal fee,
        String purpose,
        RequestStatus status,
        String remarks,
        String paymentStatus,
        String paymentMethod,
        String paymentReferenceNo,
        Instant paidAt,
        String residentName,
        Instant createdAt) {
}
