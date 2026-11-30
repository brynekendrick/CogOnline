package com.barangay.dto;

import com.barangay.model.RequestRow;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record RequestResponse(
        long id,
        String referenceNo,
        String type,
        BigDecimal fee,
        String purpose,
        String status,
        String statusCode,
        String remarks,
        String paymentStatus,
        String paymentMethod,
        String paymentReferenceNo,
        Instant paidAt,
        String residentName,
        Instant createdAt,
        List<HistoryResponse> history) {

    public static RequestResponse from(RequestRow r, List<HistoryResponse> history) {
        return new RequestResponse(r.id(), r.referenceNo(), r.typeName(), r.fee(), r.purpose(),
                r.status().label(), r.status().name(), r.remarks(), r.paymentStatus(),
                r.paymentMethod(), r.paymentReferenceNo(), r.paidAt(),
                r.residentName(), r.createdAt(), history);
    }
}
