package com.barangay.dto;

import com.barangay.domain.RequestStatus;
import com.barangay.model.ServiceRequest;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/** Full request view: everything the detail page shows, including the audit trail. */
public record RequestDetailResponse(
        long id,
        String referenceNo,
        long userId,
        String type,
        String residentName,
        String residentPhotoPath,
        String purpose,
        BigDecimal fee,
        String statusCode,
        String status,
        String paymentStatus,
        String paymentMethod,
        String paymentReferenceNo,
        Instant paymentSubmittedAt,
        String remarks,
        Instant createdAt,
        Instant updatedAt,
        List<StatusHistoryResponse> history) {

    public static RequestDetailResponse from(ServiceRequest r, List<StatusHistoryResponse> history) {
        RequestStatus s = RequestStatus.parse(r.status());
        return new RequestDetailResponse(
                r.id(),
                r.referenceNo(),
                r.userId(),
                r.documentTypeName(),
                r.residentName(),
                r.residentPhotoPath(),
                r.purpose(),
                r.feeAmount(),
                s.name(),
                s.label(),
                r.paymentStatus(),
                r.paymentMethod(),
                r.paymentReferenceNo(),
                r.paymentSubmittedAt(),
                r.adminRemarks(),
                r.createdAt(),
                r.updatedAt(),
                history);
    }
}
