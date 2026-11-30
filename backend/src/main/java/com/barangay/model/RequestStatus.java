package com.barangay.model;

import java.util.List;

/** Certificate request lifecycle (SRS FR2.2 / FR2.3). */
public enum RequestStatus {
    SUBMITTED("Submitted"),
    UNDER_REVIEW("Under Review"),
    APPROVED("Approved"),
    REJECTED("Rejected"),
    READY_FOR_PICKUP("Ready for Pickup");

    private final String label;

    RequestStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean canTransitionTo(RequestStatus next) {
        return switch (this) {
            case SUBMITTED -> next == UNDER_REVIEW || next == REJECTED;
            case UNDER_REVIEW -> next == APPROVED || next == REJECTED;
            case APPROVED -> next == READY_FOR_PICKUP;
            case REJECTED, READY_FOR_PICKUP -> false;
        };
    }

    /** Statuses that still count as an open request (one allowed per resident per certificate type). */
    public static List<RequestStatus> activeStatuses() {
        return List.of(SUBMITTED, UNDER_REVIEW, APPROVED);
    }
}
