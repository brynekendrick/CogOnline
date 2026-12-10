package com.barangay.controller;

import com.barangay.service.AddressLookupService;
import com.barangay.service.AddressLookupService.GeoItem;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Address suggestions from the external PSGC API, used by the profile forms.
 * Public route: the data is already public reference information.
 */
@RestController
@RequestMapping("/api/address")
public class AddressController {

    private final AddressLookupService addresses;

    public AddressController(AddressLookupService addresses) {
        this.addresses = addresses;
    }

    @GetMapping("/provinces")
    public List<GeoItem> provinces() {
        return addresses.provinces();
    }

    @GetMapping("/cities")
    public List<GeoItem> cities() {
        return addresses.citiesAndMunicipalities();
    }
}
