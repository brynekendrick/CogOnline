package com.barangay.service;

import com.barangay.model.User;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * External integration #1 of 2: a notification gateway (email / SMS / chat
 * webhook). Used to deliver password-reset codes. The call is made from the
 * Spring Boot backend only, and any failure is logged and handled gracefully so
 * a down gateway never breaks password recovery (ISS-03 fix: the reset token is
 * delivered out-of-band instead of being shown on screen).
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final RestTemplate rest;
    private final String webhookUrl;

    public NotificationService(RestTemplate rest,
                               @Value("${app.notify.webhook-url:}") String webhookUrl) {
        this.rest = rest;
        this.webhookUrl = webhookUrl;
    }

    public boolean isConfigured() {
        return webhookUrl != null && !webhookUrl.isBlank();
    }

    /**
     * Sends the reset code. When no gateway is configured (local development)
     * the code is written to the server log only — never to the HTTP response.
     */
    public void sendPasswordResetCode(User user, String rawToken, Instant expiresAt) {
        String body = "Hi " + user.firstName() + ",\n\n"
                + "Use this code to reset your CogOnline password:\n\n"
                + rawToken + "\n\n"
                + "It expires at " + expiresAt + ". If you did not request this, ignore this message.";

        if (!isConfigured()) {
            log.warn("Notification gateway not configured. Reset code for user '{}' (deliver manually): {}",
                    user.username(), rawToken);
            return;
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("channel", "email");
        payload.put("to", user.email());
        payload.put("phone", user.phone());
        payload.put("subject", "Your CogOnline password reset code");
        payload.put("body", body);

        try {
            rest.postForEntity(webhookUrl, payload, String.class);
            log.info("Password reset code dispatched for user '{}'", user.username());
        } catch (RestClientException e) {
            // Never leak the token or the exception detail to the caller.
            log.error("Notification gateway call failed for user '{}': {}", user.username(), e.getMessage());
        }
    }
}
