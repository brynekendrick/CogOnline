package com.barangay.dto;

import com.barangay.model.DocumentType;
import java.math.BigDecimal;

public record DocumentTypeResponse(long id, String name, BigDecimal fee, String requirements) {
    public static DocumentTypeResponse from(DocumentType t) {
        return new DocumentTypeResponse(t.id(), t.name(), t.fee(), t.requirements());
    }
}
