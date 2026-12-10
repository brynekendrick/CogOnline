package com.barangay.model;

import java.time.Instant;
import java.time.LocalDate;

public record User(
        long id,
        String firstName,
        String middleName,
        String lastName,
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
        String passwordHash,
        String role,
        boolean active,
        String photoPath,
        String photoMime,
        Instant photoUpdatedAt,
        Instant tokenValidAfter,
        Instant createdAt,
        Instant updatedAt) {

    public String fullName() {
        return String.join(" ",
                java.util.stream.Stream.of(firstName, middleName, lastName)
                        .filter(s -> s != null && !s.isBlank())
                        .toList());
    }
}
