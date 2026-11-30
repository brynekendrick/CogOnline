package com.barangay.dto;

import com.barangay.model.HistoryRow;
import java.time.Instant;

public record HistoryResponse(String from, String to, String remarks, String changedBy, Instant changedAt) {
    public static HistoryResponse from(HistoryRow h) {
        return new HistoryResponse(
                h.oldStatus() == null ? null : h.oldStatus().label(),
                h.newStatus().label(),
                h.remarks(),
                h.changedByName(),
                h.changedAt());
    }
}
