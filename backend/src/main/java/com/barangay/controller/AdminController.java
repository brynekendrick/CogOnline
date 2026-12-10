package com.barangay.controller;

import com.barangay.dto.DashboardStatsResponse;
import com.barangay.dto.ResidentDetailResponse;
import com.barangay.dto.ResidentPageResponse;
import com.barangay.dto.SetActiveRequest;
import com.barangay.dto.UpdateProfileRequest;
import com.barangay.dto.UserResponse;
import com.barangay.service.AdminResidentService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

/**
 * Administrator-only resident management and dashboard statistics.
 * Every route is additionally guarded by Spring Security ({@code /api/admin/**}).
 */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminResidentService service;

    public AdminController(AdminResidentService service) {
        this.service = service;
    }

    @GetMapping("/stats")
    public DashboardStatsResponse stats(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        return service.stats(authHeader);
    }

    @GetMapping("/residents")
    public ResidentPageResponse residents(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(value = "q", required = false) String query,
            @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", defaultValue = "1") int page,
            @RequestParam(value = "size", defaultValue = "10") int size) {
        Boolean activeFilter = parseStatus(status);
        return service.listResidents(authHeader, query, activeFilter, page, size);
    }

    @GetMapping("/residents/{id}")
    public ResidentDetailResponse resident(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id) {
        return service.getResident(authHeader, id);
    }

    @PutMapping("/residents/{id}")
    public UserResponse updateResident(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id,
            @Valid @RequestBody UpdateProfileRequest req) {
        return service.updateResident(authHeader, id, req);
    }

    @PatchMapping("/residents/{id}/active")
    public UserResponse setActive(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id,
            @Valid @RequestBody SetActiveRequest req) {
        return service.setActive(authHeader, id, req.active());
    }

    /** "active" / "inactive" -> Boolean; anything else means "no filter". */
    private Boolean parseStatus(String status) {
        if (status == null || status.isBlank()) return null;
        return switch (status.trim().toLowerCase()) {
            case "active" -> Boolean.TRUE;
            case "inactive", "pending" -> Boolean.FALSE;
            default -> null;
        };
    }
}
