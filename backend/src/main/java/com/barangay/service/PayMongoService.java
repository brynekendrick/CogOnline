package com.barangay.service;

import com.barangay.exception.ApiException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * External integration: PayMongo e-wallet checkout (GCash / Maya). Calls originate
 * from Spring Boot itself with strict connect/read timeouts; the secret key is read
 * from the environment and is never sent to React. When PayMongo is unreachable or
 * unconfigured the resident gets a clear, mapped error instead of a hang or a 500.
 */
@Service
public class PayMongoService {

    private static final Logger log = LoggerFactory.getLogger(PayMongoService.class);

    /** Where to send the browser to pay, plus PayMongo's checkout session id. */
    public record Checkout(String checkoutId, String checkoutUrl, String status) {
    }

    /** Result of re-checking a checkout session with PayMongo. */
    public record CheckoutStatus(boolean paid, String referenceNo) {
    }

    private final RestTemplate rest;
    private final String secretKey;
    private final String baseUrl;
    private final String successUrl;
    private final String cancelUrl;

    public PayMongoService(RestTemplate rest,
                           @Value("${app.paymongo.secret-key:}") String secretKey,
                           @Value("${app.paymongo.base-url:https://api.paymongo.com}") String baseUrl,
                           @Value("${app.paymongo.success-url:}") String successUrl,
                           @Value("${app.paymongo.cancel-url:}") String cancelUrl) {
        this.rest = rest;
        this.secretKey = secretKey == null ? "" : secretKey.trim();
        this.baseUrl = stripTrailingSlash(baseUrl);
        this.successUrl = successUrl;
        this.cancelUrl = cancelUrl;
    }

    public boolean isConfigured() {
        return !secretKey.isBlank();
    }

    /** Creates a hosted checkout session for a request fee. */
    public Checkout createCheckout(String referenceNo, String itemName, BigDecimal amount) {
        requireConfigured();
        long centavos = amount.movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact();

        Map<String, Object> payload = Map.of("data", Map.of("attributes", Map.of(
                "description", "Barangay fee for request " + referenceNo,
                "line_items", List.of(Map.of(
                        "currency", "PHP",
                        "amount", centavos,
                        "name", itemName,
                        "quantity", 1)),
                "payment_method_types", List.of("gcash", "paymaya"),
                "success_url", successUrl,
                "cancel_url", cancelUrl)));

        try {
            Map<String, Object> response = rest.exchange(baseUrl + "/v1/checkout_sessions",
                    HttpMethod.POST, new HttpEntity<>(payload, authorizedHeaders()), Map.class).getBody();
            Map<String, Object> data = asMap(response == null ? null : response.get("data"));
            Map<String, Object> attributes = data == null ? null : asMap(data.get("attributes"));
            String id = str(data == null ? null : data.get("id"));
            String url = str(attributes == null ? null : attributes.get("checkout_url"));
            String status = str(attributes == null ? null : attributes.get("status"));
            if (id == null || url == null) {
                log.error("PayMongo returned an unexpected checkout payload for request {}", referenceNo);
                throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMONGO_UNAVAILABLE");
            }
            return new Checkout(id, url, status);
        } catch (RestClientException e) {
            log.error("PayMongo checkout failed for request {}: {}", referenceNo, safeError(e));
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMONGO_UNAVAILABLE");
        }
    }

    /** Re-checks a checkout session; a non-empty payments list means it was paid. */
    public CheckoutStatus retrieveStatus(String checkoutId) {
        requireConfigured();
        try {
            Map<String, Object> response = rest.exchange(baseUrl + "/v1/checkout_sessions/" + checkoutId,
                    HttpMethod.GET, new HttpEntity<>(authorizedHeaders()), Map.class).getBody();
            Map<String, Object> data = asMap(response == null ? null : response.get("data"));
            Map<String, Object> attributes = data == null ? null : asMap(data.get("attributes"));
            Object payments = attributes == null ? null : attributes.get("payments");
            if (payments instanceof List<?> list && !list.isEmpty()) {
                Map<String, Object> payment = asMap(list.get(0));
                Map<String, Object> attrs = payment == null ? null : asMap(payment.get("attributes"));
                String ref = str(payment == null ? null : payment.get("id"));
                String reported = str(attrs == null ? null : attrs.get("reference_number"));
                if (reported != null) {
                    ref = reported;
                }
                return new CheckoutStatus(true, ref);
            }
            return new CheckoutStatus(false, null);
        } catch (RestClientException e) {
            log.error("PayMongo status check failed for session {}: {}", checkoutId, safeError(e));
            throw new ApiException(HttpStatus.BAD_GATEWAY, "PAYMONGO_UNAVAILABLE");
        }
    }

    // ------------------------------------------------------------------

    private void requireConfigured() {
        if (!isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "PAYMONGO_NOT_CONFIGURED");
        }
    }

    private HttpHeaders authorizedHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));
        String basic = Base64.getEncoder()
                .encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));
        headers.set("Authorization", "Basic " + basic);
        return headers;
    }

    /** Logs the status/type only, never the URL or body (which can carry credentials). */
    private static String safeError(RestClientException e) {
        if (e instanceof HttpStatusCodeException h) {
            return "HTTP " + h.getStatusCode().value();
        }
        return e.getClass().getSimpleName();
    }

    private static String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private static String stripTrailingSlash(String url) {
        if (url == null) {
            return "";
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }
}
