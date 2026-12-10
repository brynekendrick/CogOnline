package com.barangay.controller;

import com.barangay.dto.DocumentTypeResponse;
import com.barangay.dto.UpdateFeeRequest;
import com.barangay.service.DocumentRequestService;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/document-types")
public class DocumentTypeController {

    private final DocumentRequestService service;

    public DocumentTypeController(DocumentRequestService service) {
        this.service = service;
    }

    @GetMapping
    public List<DocumentTypeResponse> list() {
        return service.listTypes();
    }

    @PutMapping("/{id}/fee")
    public DocumentTypeResponse updateFee(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @PathVariable("id") long id,
            @Valid @RequestBody UpdateFeeRequest req) {
        return service.updateFee(authHeader, id, req.fee());
    }
}
