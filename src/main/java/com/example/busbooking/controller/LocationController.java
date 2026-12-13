package com.example.busbooking.controller;

import com.example.busbooking.dto.location.response.LocationResponse;
import com.example.busbooking.service.LocationService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.util.List;

@RestController
@RequestMapping("/api/locations")
@RequiredArgsConstructor
public class LocationController {
    private final LocationService locationService;

    @GetMapping
    @Operation(summary = "List locations for trip search")
    public List<LocationResponse> list(@RequestParam(required = false) String q) {
        return locationService.list(q);
    }
}
