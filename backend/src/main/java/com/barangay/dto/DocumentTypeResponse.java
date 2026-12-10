package com.barangay.dto;

import com.barangay.model.DocumentType;
import java.math.BigDecimal;

public record DocumentTypeResponse(
        long id,
        String code,
        String name,
        String description,
        String requirements,
        BigDecimal fee,
        boolean active) {

    public static DocumentTypeResponse from(DocumentType t) {
        return new DocumentTypeResponse(
                t.id(), t.code(), t.name(), t.description(), t.requirements(), t.fee(), t.active());
    }
}
