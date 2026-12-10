package com.barangay.dto;

import com.barangay.model.User;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** Full resident record plus their document-request history, for the admin detail view. */
public record ResidentDetailResponse(
        long id,
        String firstName,
        String middleName,
        String lastName,
        String fullName,
        String username,
        String email,
        String phone,
        LocalDate dob,
        String civilStatus,
        String street,
        String purok,
        String barangay,
        String city,
        String province,
        String postalCode,
        boolean active,
        String photoPath,
        Instant createdAt,
        Instant updatedAt,
        List<RequestSummaryResponse> requests) {

    public static ResidentDetailResponse from(User u, List<RequestSummaryResponse> requests) {
        return new ResidentDetailResponse(
                u.id(), u.firstName(), u.middleName(), u.lastName(), u.fullName(),
                u.username(), u.email(), u.phone(), u.dob(), u.civilStatus(),
                u.street(), u.purok(), u.barangay(), u.city(), u.province(), u.postalCode(),
                u.active(), u.photoPath(), u.createdAt(), u.updatedAt(), requests);
    }
}
