package com.barangay.domain;

/** Payment states for a document request. */
public enum PaymentStatus {
    NOT_REQUIRED, // free certificate
    UNPAID,       // fee > 0 and not yet paid
    PAID;         // resident submitted proof and admin confirmed

    public static PaymentStatus parse(String value) {
        return PaymentStatus.valueOf(value.trim().toUpperCase());
    }
}
