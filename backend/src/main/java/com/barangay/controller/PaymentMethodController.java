package com.barangay.controller;

import com.barangay.dto.PaymentMethodResponse;
import com.barangay.service.DocumentRequestService;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payment-methods")
public class PaymentMethodController {

    private final DocumentRequestService service;

    public PaymentMethodController(DocumentRequestService service) {
        this.service = service;
    }

    @GetMapping
    public List<PaymentMethodResponse> list() {
        return service.listPaymentMethods();
    }
}
