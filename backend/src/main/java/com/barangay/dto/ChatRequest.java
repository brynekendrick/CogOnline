package com.barangay.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A single question sent to the "Cog" help assistant. */
public record ChatRequest(
        @NotBlank(message = "Enter a message.")
        @Size(max = 1000, message = "Keep your message under 1000 characters.")
        String message) {
}
