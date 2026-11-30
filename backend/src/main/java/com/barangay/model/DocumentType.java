package com.barangay.model;

import java.math.BigDecimal;

public record DocumentType(long id, String name, BigDecimal fee, String requirements) {
}
