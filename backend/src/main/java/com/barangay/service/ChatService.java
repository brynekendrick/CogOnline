package com.barangay.service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Service
public class ChatService {

    private static final Logger log = LoggerFactory.getLogger(ChatService.class);

    public static final String FALLBACK_REPLY =
            "The assistant is temporarily unavailable. You can still register, request documents, "
                    + "pay fees and track your requests from the menu.";

    private static final String SYSTEM_PROMPT = """
            You are "Cog", the assistant of CogOnline, the Barangay Santa Elena resident
            e-services portal in the Philippines. Help residents understand how to register,
            request barangay certificates (clearance, residency, indigency, business clearance,
            first-time job seeker, good moral), pay fees (GCash/Maya via PayMongo, or cash at the
            barangay hall), and track the status of a request. Answer briefly, friendly and in
            plain language. If you are unsure, tell the user to contact the barangay hall.
            """;

    private final RestTemplate rest;
    private final String apiKey;
    private final List<String> models;
    private final String baseUrl;

    public ChatService(
            RestTemplate rest,
            @Value("${app.gemini.api-key:}") String apiKey,
            @Value("${app.gemini.model:gemini-3.5-flash}") String model,
            @Value("${app.gemini.fallback-models:gemini-3.6-flash,gemini-3-flash-preview,gemini-flash-lite-latest}")
            String fallbackModels,
            @Value("${app.gemini.base-url:https://generativelanguage.googleapis.com}") String baseUrl) {

        this.rest = rest;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.models = buildModels(model, fallbackModels);

        this.baseUrl = baseUrl == null ? ""
                : (baseUrl.endsWith("/")
                        ? baseUrl.substring(0, baseUrl.length() - 1)
                        : baseUrl);
    }

    public boolean isConfigured() {
        return !apiKey.isBlank();
    }

    public String reply(String message) {

        if (!isConfigured()) {
            log.warn("Gemini assistant not configured; returning fallback reply.");
            return FALLBACK_REPLY;
        }

        Map<String, Object> payload = Map.of(
                "system_instruction",
                Map.of("parts", List.of(Map.of("text", SYSTEM_PROMPT))),
                "contents",
                List.of(Map.of(
                        "role", "user",
                        "parts", List.of(Map.of("text", message)))));

        String lastError = "no model attempted";

        for (String candidate : models) {

            String endpoint = baseUrl
                    + "/v1beta/models/" + candidate
                    + ":generateContent?key=" + apiKey;

            try {
                Map<String, Object> response = rest.postForObject(
                        endpoint,
                        new HttpEntity<>(payload, jsonHeaders()),
                        Map.class);

                String text = extractText(response);

                if (text == null || text.isBlank()) {
                    lastError = "empty response";
                    log.warn("Gemini model {} returned an empty response. Trying the next model.", candidate);
                    continue;
                }

                return text.trim();

            } catch (HttpStatusCodeException e) {
                lastError = "HTTP " + e.getStatusCode().value();
                log.warn("Gemini model {} returned {}. Trying the next model.", candidate, lastError);
            } catch (ResourceAccessException e) {
                lastError = e.getClass().getSimpleName();
                log.warn("Gemini model {} was unreachable ({}). Trying the next model.", candidate, lastError);
            } catch (RestClientException e) {
                lastError = e.getClass().getSimpleName();
                log.warn("Gemini model {} call failed ({}). Trying the next model.", candidate, lastError);
            }
        }

        log.error("Gemini assistant call failed on all {} model(s); last error: {}.",
                models.size(), lastError);

        return FALLBACK_REPLY;
    }

    /** Builds the ordered model list: the primary model first, then the fallbacks, without duplicates. */
    private static List<String> buildModels(String primary, String fallbacks) {

        List<String> result = new ArrayList<>();

        addModel(result, primary == null || primary.isBlank() ? "gemini-3.5-flash" : primary);

        if (fallbacks != null) {
            for (String name : fallbacks.split(",")) {
                addModel(result, name);
            }
        }

        return result;
    }

    private static void addModel(List<String> models, String name) {

        String trimmed = name == null ? "" : name.trim();

        if (!trimmed.isEmpty() && !models.contains(trimmed)) {
            models.add(trimmed);
        }
    }

    @SuppressWarnings("unchecked")
    private static String extractText(Map<String, Object> response) {

        if (response == null) {
            return null;
        }

        if (!(response.get("candidates") instanceof List<?> candidates)
                || candidates.isEmpty()) {
            return null;
        }

        if (!(candidates.get(0) instanceof Map<?, ?> candidateRaw)) {
            return null;
        }

        Object content = ((Map<String, Object>) candidateRaw).get("content");

        if (!(content instanceof Map<?, ?> contentRaw)) {
            return null;
        }

        Object parts = ((Map<String, Object>) contentRaw).get("parts");

        if (!(parts instanceof List<?> partsList) || partsList.isEmpty()) {
            return null;
        }

        if (!(partsList.get(0) instanceof Map<?, ?> part)) {
            return null;
        }

        Object text = ((Map<String, Object>) part).get("text");

        return text == null ? null : String.valueOf(text);
    }

    private static HttpHeaders jsonHeaders() {

        HttpHeaders headers = new HttpHeaders();

        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setAccept(List.of(MediaType.APPLICATION_JSON));

        return headers;
    }
}
