package com.barangay.service;

import com.barangay.domain.PaymentStatus;
import com.barangay.domain.RequestStatus;
import com.barangay.dto.CreateRequestRequest;
import com.barangay.dto.DocumentTypeResponse;
import com.barangay.dto.PaymentMethodResponse;
import com.barangay.dto.PayMongoCheckoutResponse;
import com.barangay.dto.RequestDetailResponse;
import com.barangay.dto.RequestSummaryResponse;
import com.barangay.dto.StatusHistoryResponse;
import com.barangay.dto.SubmitPaymentRequest;
import com.barangay.dto.UpdateStatusRequest;
import com.barangay.exception.ApiException;
import com.barangay.model.DocumentType;
import com.barangay.model.ServiceRequest;
import com.barangay.model.User;
import com.barangay.repository.DocumentTypeRepository;
import com.barangay.repository.RequestStatusHistoryRepository;
import com.barangay.repository.ServiceRequestRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Document request workflow and the resident-facing payment step.
 * Status machine: SUBMITTED -> UNDER_REVIEW -> APPROVED -> READY_FOR_PICKUP,
 * plus REJECTED. Payment must be confirmed before a fee-based request is approved.
 */
@Service
public class DocumentRequestService {

    private static final List<PaymentMethodResponse> PAYMENT_METHODS = List.of(
            new PaymentMethodResponse(
                    "GCASH", "GCash (e-wallet)", true,
                    "Barangay Santa Elena", "0917 000 0000",
                    "Send the exact fee to the barangay GCash number, then enter the reference "
                            + "number shown on your receipt."),
            new PaymentMethodResponse(
                    "MAYA", "Maya (e-wallet)", true,
                    "Barangay Santa Elena", "0917 000 0000",
                    "Send the exact fee to the barangay Maya number, then enter the reference "
                            + "number shown on your receipt."),
            new PaymentMethodResponse(
                    "CASH", "Cash at barangay hall (walk-in)", false,
                    null, null,
                    "Visit the barangay hall and pay the fee at the counter. Staff will confirm "
                            + "your payment once received."));

    private final AuthService auth;
    private final DocumentTypeRepository documentTypes;
    private final ServiceRequestRepository requests;
    private final RequestStatusHistoryRepository history;
    private final PayMongoService paymongo;

    public DocumentRequestService(AuthService auth,
                                  DocumentTypeRepository documentTypes,
                                  ServiceRequestRepository requests,
                                  RequestStatusHistoryRepository history,
                                  PayMongoService paymongo) {
        this.auth = auth;
        this.documentTypes = documentTypes;
        this.requests = requests;
        this.history = history;
        this.paymongo = paymongo;
    }

    // ------------------------------------------------------------------
    // Certificate catalogue
    // ------------------------------------------------------------------

    public List<DocumentTypeResponse> listTypes() {
        return documentTypes.findAllActive().stream().map(DocumentTypeResponse::from).toList();
    }

    public List<PaymentMethodResponse> listPaymentMethods() {
        return PAYMENT_METHODS;
    }

    @Transactional
    public DocumentTypeResponse updateFee(String authHeader, long id, BigDecimal fee) {
        auth.requireAdmin(authHeader);
        DocumentType type = documentTypes.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_TYPE_NOT_FOUND"));
        documentTypes.updateFee(type.id(), fee);
        return DocumentTypeResponse.from(new DocumentType(
                type.id(), type.code(), type.name(), type.description(), type.requirements(),
                fee, type.active()));
    }

    // ------------------------------------------------------------------
    // Requests
    // ------------------------------------------------------------------

    @Transactional
    public RequestDetailResponse create(String authHeader, CreateRequestRequest req) {
        User resident = auth.requireUser(authHeader);
        if (!"RESIDENT".equalsIgnoreCase(resident.role())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN");
        }

        DocumentType type = documentTypes.findById(req.typeId())
                .filter(DocumentType::active)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_TYPE_NOT_FOUND"));

        if (requests.existsOpenRequest(resident.id(), type.id())) {
            throw new ApiException(HttpStatus.CONFLICT, "DUPLICATE_ACTIVE_REQUEST");
        }

        BigDecimal fee = type.fee() == null ? BigDecimal.ZERO : type.fee();
        String paymentStatus = fee.signum() == 0
                ? PaymentStatus.NOT_REQUIRED.name()
                : PaymentStatus.UNPAID.name();

        long id = requests.insert(resident.id(), type.id(), req.purpose().trim(), fee, paymentStatus);
        history.record(id, null, RequestStatus.SUBMITTED.name(), "Request submitted", resident.id());
        return detail(id);
    }

    public List<RequestSummaryResponse> myRequests(String authHeader) {
        User resident = auth.requireUser(authHeader);
        return requests.findByUser(resident.id()).stream().map(RequestSummaryResponse::from).toList();
    }

    public List<RequestSummaryResponse> queue(String authHeader, String status) {
        auth.requireAdmin(authHeader);
        String normalized = null;
        if (status != null && !status.isBlank()) {
            try {
                normalized = RequestStatus.parse(status).name();
            } catch (IllegalArgumentException e) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS_TRANSITION");
            }
        }
        return requests.findQueue(normalized).stream().map(RequestSummaryResponse::from).toList();
    }

    public RequestDetailResponse get(String authHeader, long id) {
        User caller = auth.requireUser(authHeader);
        ServiceRequest request = requests.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND"));
        boolean admin = "ADMIN".equalsIgnoreCase(caller.role());
        if (!admin && request.userId() != caller.id()) {
            // Do not reveal that another resident's request exists.
            throw new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND");
        }
        return toDetail(request);
    }

    @Transactional
    public RequestDetailResponse updateStatus(String authHeader, long id, UpdateStatusRequest req) {
        User admin = auth.requireAdmin(authHeader);
        ServiceRequest request = requests.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND"));

        RequestStatus current = RequestStatus.parse(request.status());
        RequestStatus target;
        try {
            target = RequestStatus.parse(req.status());
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_STATUS_TRANSITION");
        }

        if (!current.canTransitionTo(target)) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION");
        }

        String remarks = req.remarks() == null ? null : req.remarks().trim();
        if (target == RequestStatus.REJECTED && (remarks == null || remarks.isEmpty())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REMARKS_REQUIRED");
        }
        if (target == RequestStatus.APPROVED
                && request.feeAmount().signum() > 0
                && !PaymentStatus.PAID.name().equals(request.paymentStatus())) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_REQUIRED");
        }

        // Preserve useful remarks rather than wiping them on every transition.
        String storedRemarks = remarks == null || remarks.isEmpty()
                ? request.adminRemarks()
                : remarks;

        int updated = requests.updateStatus(id, target.name(), storedRemarks, admin.id());
        if (updated != 1) {
            throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATUS_TRANSITION");
        }
        history.record(id, current.name(), target.name(), remarks, admin.id());
        return detail(id);
    }

    @Transactional
    public RequestDetailResponse submitPayment(String authHeader, long id, SubmitPaymentRequest req) {
        User resident = auth.requireUser(authHeader);
        ServiceRequest request = requests.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND"));

        if (request.userId() != resident.id()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND");
        }

        String status = request.paymentStatus();
        if (PaymentStatus.NOT_REQUIRED.name().equals(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_NOT_REQUIRED");
        }
        if (PaymentStatus.PAID.name().equals(status) || request.paymentReferenceNo() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_SUBMITTED");
        }

        PaymentMethodResponse method = PAYMENT_METHODS.stream()
                .filter(m -> m.code().equalsIgnoreCase(req.method().trim()))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_METHOD"));

        String reference = req.referenceNo() == null ? null : req.referenceNo().trim();
        if (method.requiresReference() && (reference == null || reference.isEmpty())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_REFERENCE_REQUIRED");
        }

        int updated = requests.submitPayment(id, method.code(), reference);
        if (updated != 1) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_SUBMITTED");
        }
        return detail(id);
    }

    @Transactional
    public RequestDetailResponse confirmPayment(String authHeader, long id) {
        User admin = auth.requireAdmin(authHeader);
        ServiceRequest request = requests.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND"));

        if (PaymentStatus.NOT_REQUIRED.name().equals(request.paymentStatus())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_NOT_REQUIRED");
        }
        if (PaymentStatus.UNPAID.name().equals(request.paymentStatus())) {
            requests.confirmPayment(id, admin.id());
        }
        return detail(id);
    }

    // ------------------------------------------------------------------
    // PayMongo e-wallet checkout (external integration)
    // ------------------------------------------------------------------

    /** Resident starts an online GCash/Maya checkout for this request's fee. */
    @Transactional
    public PayMongoCheckoutResponse startPayMongoCheckout(String authHeader, long id) {
        User resident = auth.requireUser(authHeader);
        ServiceRequest request = requests.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND"));
        if (request.userId() != resident.id()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND");
        }
        String status = request.paymentStatus();
        if (PaymentStatus.NOT_REQUIRED.name().equals(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMENT_NOT_REQUIRED");
        }
        if (PaymentStatus.PAID.name().equals(status) || request.paymentReferenceNo() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMENT_ALREADY_SUBMITTED");
        }

        PayMongoService.Checkout checkout = paymongo.createCheckout(
                request.referenceNo(), request.documentTypeName(), request.feeAmount());
        requests.savePayMongoCheckout(id, checkout.checkoutId(), checkout.status());
        return new PayMongoCheckoutResponse(checkout.checkoutId(), checkout.checkoutUrl());
    }

    /** Resident returns from PayMongo; verify the session and record the payment. */
    @Transactional
    public RequestDetailResponse verifyPayMongoPayment(String authHeader, long id) {
        User resident = auth.requireUser(authHeader);
        ServiceRequest request = requests.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND"));
        if (request.userId() != resident.id()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND");
        }

        String checkoutId = requests.findPayMongoCheckoutId(id);
        if (checkoutId == null || checkoutId.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PAYMONGO_NO_CHECKOUT");
        }

        PayMongoService.CheckoutStatus status = paymongo.retrieveStatus(checkoutId);
        if (!status.paid()) {
            throw new ApiException(HttpStatus.CONFLICT, "PAYMONGO_NOT_PAID");
        }
        if (request.paymentReferenceNo() == null) {
            String reference = status.referenceNo() == null ? checkoutId : status.referenceNo();
            requests.submitPayment(id, "PAYMONGO", reference);
            requests.savePayMongoCheckout(id, checkoutId, "paid");
        }
        return detail(id);
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    private RequestDetailResponse detail(long id) {
        ServiceRequest request = requests.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "REQUEST_NOT_FOUND"));
        return toDetail(request);
    }

    private RequestDetailResponse toDetail(ServiceRequest request) {
        List<StatusHistoryResponse> trail = history.findByRequest(request.id())
                .stream().map(StatusHistoryResponse::from).toList();
        return RequestDetailResponse.from(request, trail);
    }
}
