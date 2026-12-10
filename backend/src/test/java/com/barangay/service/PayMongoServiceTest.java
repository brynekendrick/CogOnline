package com.barangay.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.barangay.exception.ApiException;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

/**
 * Verifies the PayMongo integration: a checkout is created and its status read,
 * and the external system failing (or being unconfigured) maps to a clear,
 * non-500 error instead of crashing the request.
 */
class PayMongoServiceTest {

    private PayMongoService service(RestTemplate rest, String secretKey) {
        return new PayMongoService(rest, secretKey, "https://api.paymongo.com",
                "http://localhost:5173/requests", "http://localhost:5173/requests");
    }

    @Test
    void createsCheckoutSessionAndReturnsRedirectUrl() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(anything()).andRespond(withSuccess("""
                {"data":{"id":"cs_abc123","attributes":{
                  "checkout_url":"https://checkout.paymongo.com/cs_abc123","status":"active"}}}
                """, MediaType.APPLICATION_JSON));

        PayMongoService.Checkout checkout = service(rest, "sk_test_fake")
                .createCheckout("COG-2026-0001", "Barangay Clearance", new BigDecimal("50.00"));

        assertEquals("cs_abc123", checkout.checkoutId());
        assertEquals("https://checkout.paymongo.com/cs_abc123", checkout.checkoutUrl());
        server.verify();
    }

    @Test
    void detectsPaidCheckoutSessionAndItsReference() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(anything()).andRespond(withSuccess("""
                {"data":{"id":"cs_abc123","attributes":{"status":"active",
                  "payments":[{"id":"pay_xyz","attributes":{"reference_number":"PM-777"}}]}}}
                """, MediaType.APPLICATION_JSON));

        PayMongoService.CheckoutStatus status = service(rest, "sk_test_fake").retrieveStatus("cs_abc123");

        assertTrue(status.paid());
        assertEquals("PM-777", status.referenceNo());
    }

    @Test
    void reportsUnpaidWhenNoPaymentHasBeenMadeYet() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(anything()).andRespond(withSuccess("""
                {"data":{"id":"cs_abc123","attributes":{"status":"active","payments":[]}}}
                """, MediaType.APPLICATION_JSON));

        PayMongoService.CheckoutStatus status = service(rest, "sk_test_fake").retrieveStatus("cs_abc123");

        assertFalse(status.paid());
    }

    @Test
    void mapsExternalFailureTo502InsteadOf500() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(anything()).andRespond(withServerError());

        ApiException ex = assertThrows(ApiException.class, () -> service(rest, "sk_test_fake")
                .createCheckout("COG-2026-0001", "Barangay Clearance", new BigDecimal("50.00")));

        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatus());
        assertEquals("PAYMONGO_UNAVAILABLE", ex.getMessage());
    }

    @Test
    void reports503WhenSecretKeyIsNotConfigured() {
        ApiException ex = assertThrows(ApiException.class, () -> service(new RestTemplate(), "")
                .createCheckout("COG-2026-0001", "Barangay Clearance", new BigDecimal("50.00")));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatus());
        assertEquals("PAYMONGO_NOT_CONFIGURED", ex.getMessage());
    }
}
