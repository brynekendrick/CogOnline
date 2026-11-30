package com.barangay.model;

import java.time.Instant;

public record HistoryRow(
        RequestStatus oldStatus,
        RequestStatus newStatus,
        String remarks,
        String changedByName,
        Instant changedAt) {
}
