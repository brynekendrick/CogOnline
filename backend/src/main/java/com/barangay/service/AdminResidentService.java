package com.barangay.service;

import com.barangay.dto.DashboardStatsResponse;
import com.barangay.dto.RequestSummaryResponse;
import com.barangay.dto.ResidentDetailResponse;
import com.barangay.dto.ResidentPageResponse;
import com.barangay.dto.ResidentSummaryResponse;
import com.barangay.dto.UpdateProfileRequest;
import com.barangay.dto.UserResponse;
import com.barangay.exception.ApiException;
import com.barangay.model.User;
import com.barangay.repository.ServiceRequestRepository;
import com.barangay.repository.UserRepository;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Administrator-only operations: dashboard statistics and resident management. */
@Service
public class AdminResidentService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AuthService auth;
    private final UserRepository users;
    private final ServiceRequestRepository requests;

    public AdminResidentService(AuthService auth, UserRepository users, ServiceRequestRepository requests) {
        this.auth = auth;
        this.users = users;
        this.requests = requests;
    }

    public DashboardStatsResponse stats(String authHeader) {
        auth.requireAdmin(authHeader);
        return new DashboardStatsResponse(
                users.countByRole("RESIDENT"),
                users.countActive(),
                requests.countAll(),
                requests.countByStatus("SUBMITTED"),
                requests.countByStatus("UNDER_REVIEW"),
                requests.countByStatus("APPROVED"),
                requests.countByStatus("READY_FOR_PICKUP"),
                requests.countByStatus("REJECTED"),
                requests.countByPaymentStatus("UNPAID"));
    }

    public ResidentPageResponse listResidents(String authHeader, String query, Boolean activeFilter,
                                              int page, int size) {
        auth.requireAdmin(authHeader);
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        long total = users.countResidents(query, activeFilter);
        List<ResidentSummaryResponse> items = users.searchResidents(query, activeFilter, safePage, safeSize)
                .stream().map(ResidentSummaryResponse::from).toList();
        int totalPages = (int) Math.ceil(total / (double) safeSize);

        return new ResidentPageResponse(items, total, safePage, safeSize, totalPages);
    }

    public ResidentDetailResponse getResident(String authHeader, long id) {
        auth.requireAdmin(authHeader);
        User resident = requireResident(id);
        List<RequestSummaryResponse> history = requests.findByUser(id)
                .stream().map(RequestSummaryResponse::from).toList();
        return ResidentDetailResponse.from(resident, history);
    }

    @Transactional
    public UserResponse updateResident(String authHeader, long id, UpdateProfileRequest req) {
        auth.requireAdmin(authHeader);
        requireResident(id);

        String phone = PasswordPolicy.normalizeAndValidatePhone(req.phone());
        PasswordPolicy.validateCivilStatus(req.civilStatus());
        PasswordPolicy.validateDob(req.dob());

        String email = req.email().trim().toLowerCase();
        String username = req.username().trim();

        if (users.existsByEmailExcludingUser(email, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "EMAIL_EXISTS");
        }
        if (users.existsByPhoneExcludingUser(phone, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "PHONE_EXISTS");
        }
        if (users.existsByUsernameExcludingUser(username, id)) {
            throw new ApiException(HttpStatus.CONFLICT, "USERNAME_EXISTS");
        }

        users.updateProfile(id, req, phone);
        return UserResponse.from(requireResident(id));
    }

    @Transactional
    public UserResponse setActive(String authHeader, long id, boolean active) {
        User admin = auth.requireAdmin(authHeader);
        if (admin.id() == id) {
            throw new ApiException(HttpStatus.FORBIDDEN, "CANNOT_MODIFY_OWN_ACCOUNT");
        }
        requireResident(id);
        users.updateActive(id, active);
        return UserResponse.from(requireResident(id));
    }

    /**
     * Only resident accounts may be administrated here. Admins cannot edit or
     * deactivate other administrators through this API.
     */
    private User requireResident(long id) {
        User user = users.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RESIDENT_NOT_FOUND"));
        if (!"RESIDENT".equalsIgnoreCase(user.role())) {
            throw new ApiException(HttpStatus.NOT_FOUND, "RESIDENT_NOT_FOUND");
        }
        return user;
    }
}
