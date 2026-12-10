package com.barangay.dto;

import com.barangay.model.User;
import java.time.Instant;

/** Row in the admin Resident Management table. */
public record ResidentSummaryResponse(
        long id,
        String fullName,
        String username,
        String email,
        String phone,
        boolean active,
        String photoPath,
        Instant createdAt) {

    public static ResidentSummaryResponse from(User u) {
        return new ResidentSummaryResponse(
                u.id(), u.fullName(), u.username(), u.email(), u.phone(),
                u.active(), u.photoPath(), u.createdAt());
    }
}
