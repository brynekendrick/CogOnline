package com.barangay.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.anything;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

/**
 * Verifies external-integration failure handling: when the PSGC address API is
 * slow or unavailable the feature degrades to an empty list instead of failing
 * the whole request.
 */
class AddressLookupServiceTest {

    @Test
    void returnsEmptyListWhenExternalApiIsUnavailable() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(manyTimes(), anything()).andRespond(withServerError());

        AddressLookupService service = new AddressLookupService(rest, "https://psgc.gitlab.io/api");

        assertTrue(service.provinces().isEmpty());
        assertTrue(service.citiesAndMunicipalities().isEmpty());
    }

    @Test
    void sortsResultsByNameWhenExternalApiResponds() {
        RestTemplate rest = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(rest).build();
        server.expect(manyTimes(), anything()).andRespond(withSuccess(
                "[{\"code\":\"02\",\"name\":\"Batangas\"},{\"code\":\"01\",\"name\":\"Albay\"}]",
                MediaType.APPLICATION_JSON));

        AddressLookupService service = new AddressLookupService(rest, "https://psgc.gitlab.io/api");

        List<AddressLookupService.GeoItem> provinces = service.provinces();
        assertEquals(2, provinces.size());
        assertEquals("Albay", provinces.get(0).name());
        assertEquals("Batangas", provinces.get(1).name());
    }
}
