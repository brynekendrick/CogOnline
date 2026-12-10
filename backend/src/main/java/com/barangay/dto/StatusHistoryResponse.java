package com.barangay.dto;

import com.barangay.domain.RequestStatus;
import com.barangay.model.RequestStatusHistory;
import java.time.Instant;

public record StatusHistoryResponse(
        String from,
        String to,
        String remarks,
        String changedBy,
        Instant changedAt) {

    public static StatusHistoryResponse from(RequestStatusHistory h) {
        String fromLabel = h.fromStatus() == null ? null : RequestStatus.parse(h.fromStatus()).label();
        return new StatusHistoryResponse(
                fromLabel,
                RequestStatus.parse(h.toStatus()).label(),
                h.remarks(),
                h.changedByName() == null ? "System" : h.changedByName(),
                h.changedAt());
    }
}
