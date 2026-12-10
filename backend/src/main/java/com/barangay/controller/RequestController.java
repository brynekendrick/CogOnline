package com.barangay.controller;

import com.barangay.dto.CreateRequestRequest;
import com.barangay.dto.PayMongoCheckoutResponse;
import com.barangay.dto.RequestDetailResponse;
import com.barangay.dto.RequestSummaryResponse;
import com.barangay.dto.SubmitPaymentRequest;
import com.barangay.dto.UpdateStatusRequest;
import com.barangay.service.DocumentRequestService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/requests")
public class RequestController {

    private final DocumentRequestService service;

    public RequestController(DocumentRequestService service) {
        this.service = service;
    }

    /** Residents create a new certificate request. */
    @PostMapping
    public ResponseEntity<RequestDetailResponse> create(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @Valid @RequestBody CreateRequestRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(authHeader, req));
    }

    /** The caller's own requests. */
    @GetMapping("/me")
    public List<RequestSummaryResponse> mine(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        return service.myRequests(authHeader);
    }

    /** Admin queue, optionally filtered by status. */
    @GetMapping
    public List<RequestSummaryResponse> queue(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(value = "status", required = false) String status) {
        return service.queue(authHeader, status);
    }

    @GetMapping("/{id}")
    public RequestDetailResponse get(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id) {
        return service.get(authHeader, id);
    }

    /** Admin transitions the request through the workflow. */
    @PatchMapping("/{id}/status")
    public RequestDetailResponse updateStatus(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id,
            @Valid @RequestBody UpdateStatusRequest req) {
        return service.updateStatus(authHeader, id, req);
    }

    /** Resident submits proof of payment (e-wallet reference, or walk-in cash). */
    @PostMapping("/{id}/payment")
    public RequestDetailResponse submitPayment(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id,
            @Valid @RequestBody SubmitPaymentRequest req) {
        return service.submitPayment(authHeader, id, req);
    }

    /** Admin confirms the fee has been received. */
    @PatchMapping("/{id}/payment/confirm")
    public RequestDetailResponse confirmPayment(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id) {
        return service.confirmPayment(authHeader, id);
    }

    /** Resident starts a PayMongo (GCash/Maya) checkout for this request's fee. */
    @PostMapping("/{id}/paymongo/checkout")
    public PayMongoCheckoutResponse startPayMongo(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id) {
        return service.startPayMongoCheckout(authHeader, id);
    }

    /** Resident returns from PayMongo; verify the session and record the payment. */
    @PostMapping("/{id}/paymongo/verify")
    public RequestDetailResponse verifyPayMongo(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id) {
        return service.verifyPayMongoPayment(authHeader, id);
    }
}
