package com.barangay.service;

import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

/**
 * External integration: the public PSGC (Philippine Standard Geographic Code)
 * API. Used to suggest valid province/city/municipality names. Calls originate
 * from Spring Boot with strict timeouts; if the API is unavailable the feature
 * degrades to an empty list so the rest of the app keeps working.
 */
@Service
public class AddressLookupService {

    private static final Logger log = LoggerFactory.getLogger(AddressLookupService.class);

    public record GeoItem(String code, String name) {
    }

    private final RestTemplate rest;
    private final String baseUrl;

    public AddressLookupService(RestTemplate rest,
                                @Value("${app.external.psgc.base-url}") String baseUrl) {
        this.rest = rest;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
    }

    public List<GeoItem> provinces() {
        return fetch(baseUrl + "/provinces/");
    }

    public List<GeoItem> citiesAndMunicipalities() {
        return fetch(baseUrl + "/cities-municipalities/");
    }

    @SuppressWarnings("unchecked")
    private List<GeoItem> fetch(String url) {
        try {
            List<Map<String, Object>> body = rest.getForObject(url, List.class);
            if (body == null) {
                return List.of();
            }
            return body.stream()
                    .map(item -> new GeoItem(
                            String.valueOf(item.get("code")),
                            String.valueOf(item.get("name"))))
                    .filter(i -> i.name() != null && !"null".equals(i.name()))
                    .sorted((a, b) -> a.name().compareToIgnoreCase(b.name()))
                    .toList();
        } catch (RestClientException e) {
            log.warn("PSGC address lookup unavailable ({}): {}", url, e.getMessage());
            return List.of();
        }
    }
}
