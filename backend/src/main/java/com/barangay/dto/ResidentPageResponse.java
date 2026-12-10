package com.barangay.dto;

import java.util.List;

public record ResidentPageResponse(
        List<ResidentSummaryResponse> items,
        long total,
        int page,
        int size,
        int totalPages) {
}
