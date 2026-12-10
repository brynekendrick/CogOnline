package com.barangay.model;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A document request joined with the resident and certificate type so the
 * admin views can show everything (including profile photo metadata) without
 * exposing database entities directly.
 */
public record ServiceRequest(
        long id,
        String referenceNo,
        long userId,
        String residentName,
        String residentUsername,
        String residentEmail,
        String residentPhone,
        String residentPhotoPath,
        long documentTypeId,
        String documentTypeName,
        String documentTypeCode,
        String documentRequirements,
        String purpose,
        String status,
        String paymentStatus,
        String paymentMethod,
        String paymentReferenceNo,
        Instant paymentSubmittedAt,
        BigDecimal feeAmount,
        String adminRemarks,
        Long processedBy,
        String processedByName,
        Instant paymentConfirmedAt,
        Instant createdAt,
        Instant updatedAt) {
}
