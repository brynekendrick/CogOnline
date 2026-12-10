package com.barangay.model;

import java.time.Instant;

/** One row of a request's audit trail. */
public record RequestStatusHistory(
        long id,
        long requestId,
        String fromStatus,
        String toStatus,
        String remarks,
        Long changedBy,
        String changedByName,
        Instant changedAt) {
}
