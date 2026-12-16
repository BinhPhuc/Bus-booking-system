package com.example.busbooking.controller;

import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.location.request.LocationRequest;
import com.example.busbooking.dto.location.response.LocationResponse;
import com.example.busbooking.service.LocationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
@RequestMapping("/api/admin/locations")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminLocationController {
    private final LocationService locationService;

    @GetMapping
    @Operation(summary = "List locations with optional text search")
    public PageResponse<LocationResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return PageResponse.from(locationService.search(q, PageResponse.request(page, limit)));
    }

    @PostMapping
    @Operation(summary = "Create a location")
    public ResponseEntity<LocationResponse> create(@Valid @RequestBody LocationRequest locationRequest) {
        LocationResponse locationResponse = locationService.create(locationRequest);
        return ResponseEntity.created(URI.create("/api/admin/locations/" + locationResponse.id()))
                .body(locationResponse);
    }

    @PutMapping("/{locationId}")
    @Operation(summary = "Replace a location")
    public LocationResponse update(@PathVariable Long locationId,
                                   @Valid @RequestBody LocationRequest locationRequest) {
        return locationService.update(locationId, locationRequest);
    }

    @DeleteMapping("/{locationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a location that is not referenced by any route")
    public void delete(@PathVariable Long locationId) {
        locationService.delete(locationId);
    }
}
