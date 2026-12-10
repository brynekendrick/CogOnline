package com.barangay.dto;

import com.barangay.domain.RequestStatus;
import com.barangay.model.ServiceRequest;
import java.math.BigDecimal;
import java.time.Instant;

/** Compact row used by the request tables (resident "My requests" and the admin queue). */
public record RequestSummaryResponse(
        long id,
        String referenceNo,
        String residentName,
        String type,
        String statusCode,
        String status,
        BigDecimal fee,
        String paymentStatus,
        Instant createdAt) {

    public static RequestSummaryResponse from(ServiceRequest r) {
        RequestStatus s = RequestStatus.parse(r.status());
        return new RequestSummaryResponse(
                r.id(),
                r.referenceNo(),
                r.residentName(),
                r.documentTypeName(),
                s.name(),
                s.label(),
                r.feeAmount(),
                r.paymentStatus(),
                r.createdAt());
    }
}
