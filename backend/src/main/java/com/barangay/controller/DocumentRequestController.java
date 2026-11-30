package com.barangay.controller;

import com.barangay.dto.CreateRequestDto;
import com.barangay.dto.DocumentTypeResponse;
import com.barangay.dto.PaymentMethodResponse;
import com.barangay.dto.RequestResponse;
import com.barangay.dto.SubmitPaymentDto;
import com.barangay.dto.UpdateFeeDto;
import com.barangay.dto.UpdateStatusDto;
import com.barangay.model.RequestStatus;
import com.barangay.service.DocumentRequestService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class DocumentRequestController {

    private final DocumentRequestService service;

    public DocumentRequestController(DocumentRequestService service) {
        this.service = service;
    }

    @GetMapping("/document-types")
    public List<DocumentTypeResponse> types(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        return service.listTypes(authHeader);
    }

    @GetMapping("/payment-methods")
    public List<PaymentMethodResponse> paymentMethods(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        return service.listPaymentMethods(authHeader);
    }

    @PutMapping("/document-types/{id}/fee")
    public DocumentTypeResponse updateFee(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id,
            @Valid @RequestBody UpdateFeeDto dto) {
        return service.updateFee(authHeader, id, dto);
    }

    @PostMapping("/requests")
    @ResponseStatus(HttpStatus.CREATED)
    public RequestResponse create(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @Valid @RequestBody CreateRequestDto dto) {
        return service.create(authHeader, dto);
    }

    @GetMapping("/requests/me")
    public List<RequestResponse> mine(
            @RequestHeader(value = "Authorization", required = false) String authHeader) {
        return service.listMine(authHeader);
    }

    @GetMapping("/requests")
    public List<RequestResponse> queue(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestParam(value = "status", required = false) RequestStatus status) {
        return service.listForStaff(authHeader, status);
    }

    @GetMapping("/requests/{id}")
    public RequestResponse one(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id) {
        return service.get(authHeader, id);
    }

    @PostMapping("/requests/{id}/payment")
    public RequestResponse submitPayment(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id,
            @Valid @RequestBody SubmitPaymentDto dto) {
        return service.submitPayment(authHeader, id, dto);
    }

    @PatchMapping("/requests/{id}/status")
    public RequestResponse updateStatus(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id,
            @Valid @RequestBody UpdateStatusDto dto) {
        return service.updateStatus(authHeader, id, dto);
    }
}
