package com.barangay.service;

import com.barangay.dto.CreateRequestDto;
import com.barangay.dto.DocumentTypeResponse;
import com.barangay.dto.HistoryResponse;
import com.barangay.dto.PaymentMethodResponse;
import com.barangay.dto.RequestResponse;
import com.barangay.dto.SubmitPaymentDto;
import com.barangay.dto.UpdateFeeDto;
import com.barangay.dto.UpdateStatusDto;
import com.barangay.exception.ApiException;
import com.barangay.model.DocumentType;
import com.barangay.model.RequestRow;
import com.barangay.model.RequestStatus;
import com.barangay.model.User;
import com.barangay.repository.DocumentRequestRepository;
import com.barangay.repository.DocumentTypeRepository;
import java.math.BigDecimal;
import java.time.Year;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DocumentRequestService {

    private final AuthService auth;
    private final DocumentTypeRepository types;
    private final DocumentRequestRepository requests;
    private final PaymentMethodCatalog paymentMethods;

    /** Set app.payment.enforce=true once PayMongo (Feature 3) is built: unpaid fee-based requests can't be approved. */
    private final boolean enforcePayment;

    public DocumentRequestService(AuthService auth,
                                  DocumentTypeRepository types,
                                  DocumentRequestRepository requests,
                                  PaymentMethodCatalog paymentMethods,
                                  @Value("${app.payment.enforce:false}") boolean enforcePayment) {
        this.auth = auth;
        this.types = types;
        this.requests = requests;
        this.paymentMethods = paymentMethods;
        this.enforcePayment = enforcePayment;
    }

    // ---------- Certificate types and fees (FR3.1) ----------

    public List<DocumentTypeResponse> listTypes(String authHeader) {
        auth.requireUser(authHeader);
        return types.findAll().stream().map(DocumentTypeResponse::from).toList();
    }

    @Transactional
    public DocumentTypeResponse updateFee(String authHeader, long typeId, UpdateFeeDto dto) {
        User user = auth.requireUser(authHeader);
        if (!"ADMIN".equals(user.role())) throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN");

        types.findById(typeId).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_TYPE_NOT_FOUND"));
        types.updateFee(typeId, dto.fee());
        return DocumentTypeResponse.from(types.findById(typeId).orElseThrow());
    }

    // ---------- FR2.1 + FR2.2: resident submits a request ----------

    @Transactional
    public RequestResponse create(String authHeader, CreateRequestDto dto) {
        User user = auth.requireUser(authHeader); // also rejects unverified (inactive) accounts
        if (!"RESIDENT".equals(user.role())) throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN");

        DocumentType type = types.findById(dto.typeId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_TYPE_NOT_FOUND"));

        if (requests.existsActive(user.id(), type.id())) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_ACTIVE_REQUEST");
        }

        long id = requests.nextId();
        String referenceNo = String.format("CGN-%d-%06d", Year.now().getValue(), id);
        String paymentStatus = type.fee().compareTo(BigDecimal.ZERO) == 0 ? "NOT_REQUIRED" : "UNPAID";

        requests.insert(id, user.id(), type.id(), referenceNo, dto.purpose().trim(), paymentStatus);
        requests.addHistory(id, null, RequestStatus.SUBMITTED, "Request submitted", user.id());

        return toResponse(requests.findById(id).orElseThrow());
    }

    // ---------- FR2.4: resident and staff views ----------

    public List<RequestResponse> listMine(String authHeader) {
        User user = auth.requireUser(authHeader);
        return requests.findByUser(user.id()).stream()
                .map(r -> RequestResponse.from(r, List.of()))
                .toList();
    }

    public List<RequestResponse> listForStaff(String authHeader, RequestStatus status) {
        requireStaff(auth.requireUser(authHeader));
        return requests.findAll(status).stream()
                .map(r -> RequestResponse.from(r, List.of()))
                .toList();
    }

    public RequestResponse get(String authHeader, long id) {
        User user = auth.requireUser(authHeader);
        RequestRow row = requests.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND"));

        // Residents can only open their own requests; others get the same "not found" answer.
        if (!isStaff(user) && row.userId() != user.id()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND");
        }
        return toResponse(row);
    }

    // ---------- FR3.2: payment options and reference number ----------

    public List<PaymentMethodResponse> listPaymentMethods(String authHeader) {
        auth.requireUser(authHeader);
        return paymentMethods.all();
    }

    @Transactional
    public RequestResponse submitPayment(String authHeader, long id, SubmitPaymentDto dto) {
        User user = auth.requireUser(authHeader);
        RequestRow row = requests.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND"));

        // Only the resident who owns the request may pay for it.
        if (row.userId() != user.id()) throw new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND");

        String method = dto.method().trim().toUpperCase();
        if (!paymentMethods.isValidCode(method)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_METHOD");
        }
        if ("NOT_REQUIRED".equals(row.paymentStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_NOT_REQUIRED");
        }
        if ("PAID".equals(row.paymentStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_SUBMITTED");
        }

        String reference = dto.referenceNo() == null ? "" : dto.referenceNo().trim();
        // Cash is confirmed in person, so it has no reference number.
        if (!"CASH".equals(method) && reference.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_REFERENCE_REQUIRED");
        }

        requests.submitPayment(id, method, reference.isEmpty() ? null : reference);
        return toResponse(requests.findById(id).orElseThrow());
    }

    // ---------- FR2.3 + FR2.5: staff updates status ----------

    @Transactional
    public RequestResponse updateStatus(String authHeader, long id, UpdateStatusDto dto) {
        User staff = requireStaff(auth.requireUser(authHeader));
        RequestRow row = requests.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND"));

        RequestStatus current = row.status();
        RequestStatus next = dto.status();

        if (!current.canTransitionTo(next)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION");
        }

        String remarks = dto.remarks() == null ? "" : dto.remarks().trim();
        if (next == RequestStatus.REJECTED && remarks.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REMARKS_REQUIRED");
        }
        if (enforcePayment && next == RequestStatus.APPROVED && "UNPAID".equals(row.paymentStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_REQUIRED");
        }

        String savedRemarks = remarks.isEmpty() ? null : remarks;
        if (!requests.updateStatus(id, current, next, savedRemarks)) {
            // Someone else changed it between our read and our update.
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION");
        }
        requests.addHistory(id, current, next, savedRemarks, staff.id());

        return toResponse(requests.findById(id).orElseThrow());
    }

    // ---------- helpers ----------

    private static boolean isStaff(User user) {
        return "ADMIN".equals(user.role()) || "STAFF".equals(user.role());
    }

    private static User requireStaff(User user) {
        if (!isStaff(user)) throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN");
        return user;
    }

    private RequestResponse toResponse(RequestRow row) {
        List<HistoryResponse> history = requests.history(row.id()).stream()
                .map(HistoryResponse::from).toList();
        return RequestResponse.from(row, history);
    }
}
