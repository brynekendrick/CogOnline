package com.barangay.service;

import com.barangay.exception.ApiException;
import java.time.Instant;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * External integration #2 of 2: Supabase Storage. Profile photos are stored in a
 * private Supabase bucket and served to the browser only through short-lived
 * signed URLs. The service-role key lives on the server and is never sent to React.
 */
@Service
public class StorageService {

    private static final Logger log = LoggerFactory.getLogger(StorageService.class);

    private final RestTemplate rest;
    private final String supabaseUrl;
    private final String serviceRoleKey;
    private final String bucket;
    private final long signedUrlTtlSeconds;

    public StorageService(RestTemplate rest,
                          @Value("${app.supabase.url:}") String supabaseUrl,
                          @Value("${app.supabase.service-role-key:}") String serviceRoleKey,
                          @Value("${app.supabase.photo-bucket}") String bucket,
                          @Value("${app.supabase.signed-url-ttl-seconds}") long signedUrlTtlSeconds) {
        this.rest = rest;
        this.supabaseUrl = trimTrailingSlash(supabaseUrl);
        this.serviceRoleKey = serviceRoleKey;
        this.bucket = bucket;
        this.signedUrlTtlSeconds = signedUrlTtlSeconds;
    }

    public String bucket() {
        return bucket;
    }

    public boolean isConfigured() {
        return !supabaseUrl.isBlank() && serviceRoleKey != null && !serviceRoleKey.isBlank();
    }

    private void requireConfigured() {
        if (!isConfigured()) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "STORAGE_NOT_CONFIGURED");
        }
    }

    /** Uploads (or overwrites) an object at {@code path}. */
    public void upload(String path, byte[] content, String contentType) {
        requireConfigured();
        try {
            HttpHeaders headers = authHeaders();
            headers.setContentType(MediaType.parseMediaType(contentType));
            headers.set("x-upsert", "true");
            rest.exchange(objectUrl(path), HttpMethod.PUT,
                    new HttpEntity<>(content, headers), String.class);
        } catch (RestClientException e) {
            log.error("Supabase Storage upload failed for '{}': {}", path, e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "STORAGE_UPLOAD_FAILED");
        }
    }

    /** Creates a short-lived signed URL the browser can load to display a private object. */
    public String createSignedUrl(String path) {
        requireConfigured();
        try {
            HttpHeaders headers = authHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            Map<String, Object> body = Map.of("expiresIn", signedUrlTtlSeconds);
            ResponseEntity<Map> response = rest.exchange(
                    supabaseUrl + "/storage/v1/object/sign/" + bucket + "/" + path,
                    HttpMethod.POST, new HttpEntity<>(body, headers), Map.class);

            Map<?, ?> payload = response.getBody();
            if (payload == null || payload.get("signedURL") == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "STORAGE_SIGN_FAILED");
            }
            return supabaseUrl + "/storage/v1" + payload.get("signedURL");
        } catch (RestClientException e) {
            log.error("Supabase Storage sign failed for '{}': {}", path, e.getMessage());
            throw new ApiException(HttpStatus.BAD_GATEWAY, "STORAGE_SIGN_FAILED");
        }
    }

    public Instant signedUrlExpiry() {
        return Instant.now().plusSeconds(signedUrlTtlSeconds);
    }

    /** Best-effort delete; a failure here must never break the user's request. */
    public void deleteQuietly(String path) {
        if (path == null || path.isBlank() || !isConfigured()) {
            return;
        }
        try {
            rest.exchange(objectUrl(path), HttpMethod.DELETE,
                    new HttpEntity<>(authHeaders()), String.class);
        } catch (RestClientException e) {
            log.warn("Supabase Storage delete failed for '{}': {}", path, e.getMessage());
        }
    }

    private String objectUrl(String path) {
        return supabaseUrl + "/storage/v1/object/" + bucket + "/" + path;
    }

    private HttpHeaders authHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(serviceRoleKey);
        headers.set("apikey", serviceRoleKey);
        return headers;
    }

    private static String trimTrailingSlash(String url) {
        if (url == null) return "";
        String trimmed = url.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
