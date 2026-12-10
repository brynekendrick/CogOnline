package com.barangay.dto;

/** Real database counts for the admin dashboard. */
public record DashboardStatsResponse(
        long totalResidents,
        long activeResidents,
        long totalRequests,
        long pendingRequests,
        long underReviewRequests,
        long approvedRequests,
        long readyForPickupRequests,
        long rejectedRequests,
        long unpaidRequests) {
}
