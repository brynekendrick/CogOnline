package com.barangay.dto;

/** Where the resident should be sent to pay, plus PayMongo's checkout session id. */
public record PayMongoCheckoutResponse(String checkoutId, String checkoutUrl) {
}
