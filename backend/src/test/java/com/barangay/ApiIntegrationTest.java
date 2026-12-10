package com.barangay;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.barangay.model.DocumentType;
import com.barangay.model.ServiceRequest;
import com.barangay.model.User;
import com.barangay.repository.DocumentTypeRepository;
import com.barangay.repository.PasswordResetTokenRepository;
import com.barangay.repository.RequestStatusHistoryRepository;
import com.barangay.repository.ServiceRequestRepository;
import com.barangay.repository.TokenRevocationRepository;
import com.barangay.repository.UserRepository;
import com.barangay.service.JwtService;
import com.barangay.service.NotificationService;
import com.barangay.service.StorageService;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

/**
 * End-to-end web-layer tests (MockMvc + real Spring Security filter chain + real
 * services). Repositories and the external integrations are mocked, so the suite
 * runs without a database or network access.
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration"
})
@AutoConfigureMockMvc
class ApiIntegrationTest {

    private static final long RESIDENT_ID = 1L;
    private static final long ADMIN_ID = 99L;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwt;

    @Autowired
    private PasswordEncoder encoder;

    @MockBean
    private UserRepository users;

    @MockBean
    private DocumentTypeRepository documentTypes;

    @MockBean
    private ServiceRequestRepository requests;

    @MockBean
    private RequestStatusHistoryRepository history;

    @MockBean
    private PasswordResetTokenRepository resetTokens;

    @MockBean
    private TokenRevocationRepository revocations;

    @MockBean
    private StorageService storage;

    @MockBean
    private NotificationService notifications;

    // ------------------------------------------------------------------
    // Fixtures
    // ------------------------------------------------------------------

    private String bearer(long userId, String role) {
        return "Bearer " + jwt.generate(userId, role);
    }

    private User resident() {
        return new User(RESIDENT_ID, "Juan", "Ramos", "Dela Cruz", "juandc", "juan@example.com",
                "+639171234567", LocalDate.of(1995, 3, 14), "Single", "12 Mabini St", "Purok 3",
                "Santa Elena", "Naga City", "Camarines Sur", "4400", encoder.encode("OldPass1!"),
                "RESIDENT", true, null, null, null, Instant.EPOCH, Instant.now(), Instant.now());
    }

    private User admin() {
        return new User(ADMIN_ID, "Maria", null, "Santos", "admin", "admin@barangay.gov.ph",
                "+639170000000", LocalDate.of(1985, 7, 1), "Married", "Barangay Hall", "Purok 1",
                "Santa Elena", "Naga City", "Camarines Sur", "4400", encoder.encode("AdminPass1!"),
                "ADMIN", true, null, null, null, Instant.EPOCH, Instant.now(), Instant.now());
    }

    private ServiceRequest request(long id, long ownerId, String status, BigDecimal fee,
                                   String paymentStatus, String referenceNo) {
        return new ServiceRequest(id, "COG-2026-0001", ownerId, "Juan Dela Cruz", "juandc",
                "juan@example.com", "+639171234567", null, 1L, "Barangay Clearance", "CLEARANCE",
                "Valid ID", "For employment", status, paymentStatus, null, referenceNo, null,
                fee, null, null, null, null, Instant.now(), Instant.now());
    }

    // ------------------------------------------------------------------
    // Authentication / authorization
    // ------------------------------------------------------------------

    @Test
    void unauthenticatedRequestIsRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/profile"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void malformedTokenIsRejectedWith401() throws Exception {
        mockMvc.perform(get("/api/profile").header("Authorization", "Bearer not.a.real.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void residentCannotAccessAdminEndpoints() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));

        mockMvc.perform(get("/api/admin/stats").header("Authorization", bearer(RESIDENT_ID, "RESIDENT")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanReadDashboardStatistics() throws Exception {
        when(users.findById(ADMIN_ID)).thenReturn(Optional.of(admin()));
        when(users.countByRole("RESIDENT")).thenReturn(42L);
        when(users.countActive()).thenReturn(40L);
        when(requests.countAll()).thenReturn(120L);
        when(requests.countByStatus("SUBMITTED")).thenReturn(5L);
        when(requests.countByStatus("UNDER_REVIEW")).thenReturn(3L);
        when(requests.countByStatus("APPROVED")).thenReturn(2L);
        when(requests.countByStatus("READY_FOR_PICKUP")).thenReturn(1L);
        when(requests.countByStatus("REJECTED")).thenReturn(1L);
        when(requests.countByPaymentStatus("UNPAID")).thenReturn(4L);

        mockMvc.perform(get("/api/admin/stats").header("Authorization", bearer(ADMIN_ID, "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalResidents").value(42))
                .andExpect(jsonPath("$.pendingRequests").value(5))
                .andExpect(jsonPath("$.unpaidRequests").value(4));
    }

    @Test
    void logoutRevokesThePresentedToken() throws Exception {
        mockMvc.perform(post("/api/auth/logout").header("Authorization", bearer(RESIDENT_ID, "RESIDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("LOGGED_OUT"));

        verify(revocations).revoke(anyString(), eq(RESIDENT_ID), any());
    }

    // ------------------------------------------------------------------
    // Profile management
    // ------------------------------------------------------------------

    @Test
    void validProfileUpdateReturnsUpdatedUser() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));
        when(users.existsByEmailExcludingUser(anyString(), eq(RESIDENT_ID))).thenReturn(false);
        when(users.existsByPhoneExcludingUser(anyString(), eq(RESIDENT_ID))).thenReturn(false);
        when(users.existsByUsernameExcludingUser(anyString(), eq(RESIDENT_ID))).thenReturn(false);

        mockMvc.perform(put("/api/profile")
                        .header("Authorization", bearer(RESIDENT_ID, "RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"Juan","middleName":"Ramos","lastName":"Dela Cruz",
                                 "username":"juandc","email":"juan@example.com","phone":"+639171234567",
                                 "dob":"1995-03-14","civilStatus":"Single","street":"12 Mabini St",
                                 "purok":"Purok 3","barangay":"Santa Elena","city":"Naga City",
                                 "province":"Camarines Sur","postalCode":"4400"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Juan"))
                .andExpect(jsonPath("$.role").value("RESIDENT"));

        verify(users).updateProfile(eq(RESIDENT_ID), any(), eq("+639171234567"));
    }

    @Test
    void invalidProfileUpdateIsRejectedWith400() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));

        mockMvc.perform(put("/api/profile")
                        .header("Authorization", bearer(RESIDENT_ID, "RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"firstName":"","middleName":null,"lastName":"Dela Cruz",
                                 "username":"ab","email":"not-an-email","phone":"+639171234567",
                                 "dob":"1995-03-14","civilStatus":"Single","street":"12 Mabini St",
                                 "purok":"Purok 3","barangay":"Santa Elena","city":"Naga City",
                                 "province":"Camarines Sur","postalCode":"4400"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.firstName").exists());
    }

    // ------------------------------------------------------------------
    // Request workflow / IDOR
    // ------------------------------------------------------------------

    @Test
    void residentCannotViewAnotherResidentsRequest() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));
        when(requests.findById(50L)).thenReturn(Optional.of(
                request(50L, 2L, "SUBMITTED", BigDecimal.ZERO, "NOT_REQUIRED", null)));

        mockMvc.perform(get("/api/requests/50").header("Authorization", bearer(RESIDENT_ID, "RESIDENT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("REQUEST_NOT_FOUND"));
    }

    @Test
    void adminApprovesARequestThroughTheWorkflow() throws Exception {
        when(users.findById(ADMIN_ID)).thenReturn(Optional.of(admin()));

        ServiceRequest submitted = request(10L, RESIDENT_ID, "SUBMITTED", BigDecimal.ZERO, "NOT_REQUIRED", null);
        ServiceRequest underReview = request(10L, RESIDENT_ID, "UNDER_REVIEW", BigDecimal.ZERO, "NOT_REQUIRED", null);
        when(requests.findById(10L)).thenReturn(Optional.of(submitted)).thenReturn(Optional.of(underReview));
        when(requests.updateStatus(eq(10L), eq("UNDER_REVIEW"), any(), eq(ADMIN_ID))).thenReturn(1);
        when(history.findByRequest(10L)).thenReturn(List.of());

        mockMvc.perform(patch("/api/requests/10/status")
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"UNDER_REVIEW\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value("UNDER_REVIEW"))
                .andExpect(jsonPath("$.status").value("Under Review"));

        verify(history).record(eq(10L), eq("SUBMITTED"), eq("UNDER_REVIEW"), any(), eq(ADMIN_ID));
    }

    @Test
    void invalidStatusTransitionIsRejectedWith409() throws Exception {
        when(users.findById(ADMIN_ID)).thenReturn(Optional.of(admin()));
        when(requests.findById(11L)).thenReturn(Optional.of(
                request(11L, RESIDENT_ID, "APPROVED", BigDecimal.ZERO, "NOT_REQUIRED", null)));

        mockMvc.perform(patch("/api/requests/11/status")
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"UNDER_REVIEW\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("INVALID_STATUS_TRANSITION"));
    }

    @Test
    void rejectionWithoutRemarksIsRejectedWith400() throws Exception {
        when(users.findById(ADMIN_ID)).thenReturn(Optional.of(admin()));
        when(requests.findById(12L)).thenReturn(Optional.of(
                request(12L, RESIDENT_ID, "SUBMITTED", BigDecimal.ZERO, "NOT_REQUIRED", null)));

        mockMvc.perform(patch("/api/requests/12/status")
                        .header("Authorization", bearer(ADMIN_ID, "ADMIN"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"REJECTED\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("REMARKS_REQUIRED"));
    }

    @Test
    void duplicateActiveRequestIsRejectedWith409() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));
        when(documentTypes.findById(1L)).thenReturn(Optional.of(new DocumentType(
                1L, "CLEARANCE", "Barangay Clearance", "Certificate", "Valid ID",
                new BigDecimal("50.00"), true)));
        when(requests.existsOpenRequest(RESIDENT_ID, 1L)).thenReturn(true);

        mockMvc.perform(post("/api/requests")
                        .header("Authorization", bearer(RESIDENT_ID, "RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"typeId\":1,\"purpose\":\"For employment application\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("DUPLICATE_ACTIVE_REQUEST"));
    }

    // ------------------------------------------------------------------
    // Photo upload validation
    // ------------------------------------------------------------------

    @Test
    void photoUploadRejectsUnsupportedTypeWith400() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));

        MockMultipartFile file = new MockMultipartFile(
                "file", "notes.txt", "text/plain", "not an image".getBytes());

        mockMvc.perform(multipart("/api/profile/photo").file(file)
                        .header("Authorization", bearer(RESIDENT_ID, "RESIDENT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("PHOTO_UNSUPPORTED_TYPE"));
    }

    @Test
    void photoUploadRejectsOversizedFileWith400() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));

        byte[] oversized = new byte[(5 * 1024 * 1024) + 1];
        MockMultipartFile file = new MockMultipartFile("file", "big.png", "image/png", oversized);

        mockMvc.perform(multipart("/api/profile/photo").file(file)
                        .header("Authorization", bearer(RESIDENT_ID, "RESIDENT")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("PHOTO_TOO_LARGE"));
    }

    @Test
    void photoUploadAcceptsValidPng() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));
        when(storage.createSignedUrl(anyString())).thenReturn("https://signed.example/photo");
        when(storage.signedUrlExpiry()).thenReturn(Instant.now().plusSeconds(600));

        byte[] png = new byte[] {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        MockMultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", png);

        mockMvc.perform(multipart("/api/profile/photo").file(file)
                        .header("Authorization", bearer(RESIDENT_ID, "RESIDENT")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.url").value("https://signed.example/photo"));

        verify(storage).upload(anyString(), any(), eq("image/png"));
    }

    // ------------------------------------------------------------------
    // Password change / recovery
    // ------------------------------------------------------------------

    @Test
    void changePasswordRejectsWrongCurrentPassword() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));

        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", bearer(RESIDENT_ID, "RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"WrongPass1!","newPassword":"NewPass1!",
                                 "confirmPassword":"NewPass1!"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("INVALID_CURRENT_PASSWORD"));
    }

    @Test
    void changePasswordSucceedsWithCorrectCurrentPassword() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));

        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", bearer(RESIDENT_ID, "RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"currentPassword":"OldPass1!","newPassword":"NewPass1!",
                                 "confirmPassword":"NewPass1!"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("PASSWORD_CHANGED"));

        verify(users).updatePasswordHash(eq(RESIDENT_ID), anyString());
    }

    @Test
    void forgotPasswordNeverReturnsTheResetToken() throws Exception {
        when(users.findByIdentity(eq("juandc"), eq("juan@example.com"), eq("+639171234567"),
                eq(LocalDate.of(1995, 3, 14)))).thenReturn(Optional.of(resident()));

        mockMvc.perform(post("/api/auth/forgot-password")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"juandc","email":"juan@example.com",
                                 "phone":"+639171234567","dob":"1995-03-14"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("IDENTITY_VERIFIED"))
                .andExpect(jsonPath("$.delivery").value("manual"))
                .andExpect(jsonPath("$.resetToken").doesNotExist());

        verify(notifications).sendPasswordResetCode(any(), anyString(), any());
    }

    // ------------------------------------------------------------------
    // External integrations: chatbot + PayMongo
    // ------------------------------------------------------------------

    @Test
    void chatRequiresAuthentication() throws Exception {
        mockMvc.perform(post("/api/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"How do I request a clearance?\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void chatRejectsBlankMessageWith400() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));

        mockMvc.perform(post("/api/chat")
                        .header("Authorization", bearer(RESIDENT_ID, "RESIDENT"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors.message").exists());
    }

    @Test
    void payMongoCheckoutOnAnotherResidentsRequestReturns404() throws Exception {
        when(users.findById(RESIDENT_ID)).thenReturn(Optional.of(resident()));
        when(requests.findById(50L)).thenReturn(Optional.of(
                request(50L, 2L, "SUBMITTED", new BigDecimal("50.00"), "UNPAID", null)));

        mockMvc.perform(post("/api/requests/50/paymongo/checkout")
                        .header("Authorization", bearer(RESIDENT_ID, "RESIDENT")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("REQUEST_NOT_FOUND"));
    }
}
