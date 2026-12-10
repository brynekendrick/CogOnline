package com.barangay.domain;

/**
 * Document request workflow:
 * SUBMITTED -> UNDER_REVIEW -> APPROVED -> READY_FOR_PICKUP
 * REJECTED is reachable from SUBMITTED and UNDER_REVIEW.
 */
public enum RequestStatus {
    SUBMITTED,
    UNDER_REVIEW,
    APPROVED,
    READY_FOR_PICKUP,
    REJECTED;

    public boolean canTransitionTo(RequestStatus target) {
        return switch (this) {
            case SUBMITTED -> target == UNDER_REVIEW || target == REJECTED;
            case UNDER_REVIEW -> target == APPROVED || target == REJECTED;
            case APPROVED -> target == READY_FOR_PICKUP;
            case READY_FOR_PICKUP, REJECTED -> false;
        };
    }

    public boolean isTerminal() {
        return this == READY_FOR_PICKUP || this == REJECTED;
    }

    /** Human-readable label shown in the UI and status history. */
    public String label() {
        return switch (this) {
            case SUBMITTED -> "Submitted";
            case UNDER_REVIEW -> "Under Review";
            case APPROVED -> "Approved";
            case READY_FOR_PICKUP -> "Ready for Pickup";
            case REJECTED -> "Rejected";
        };
    }

    public static RequestStatus parse(String value) {
        if (value == null) throw new IllegalArgumentException("Status is required");
        try {
            return RequestStatus.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Unknown status: " + value);
        }
    }
}
