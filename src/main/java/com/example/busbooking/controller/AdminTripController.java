package com.example.busbooking.controller;

import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.trip.request.TripRequest;
import com.example.busbooking.dto.trip.response.TripResponse;
import com.example.busbooking.enums.TripStatus;
import com.example.busbooking.service.TripService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/trips")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminTripController {
    private final TripService tripService;

    @GetMapping
    @Operation(summary = "List trips in all states with optional admin filters")
    public PageResponse<TripResponse> list(
            @RequestParam(required = false) Long routeId,
            @RequestParam(required = false) TripStatus status,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate departureDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return PageResponse.from(tripService.listForAdmin(routeId, status, departureDate,
                PageResponse.request(page, limit)));
    }

    @PostMapping
    @Operation(summary = "Create a scheduled trip using the vehicle capacity")
    @ApiResponse(responseCode = "201", description = "Scheduled trip created")
    public ResponseEntity<TripResponse> create(@Valid @RequestBody TripRequest tripRequest) {
        var tripResponse = tripService.create(tripRequest);
        return ResponseEntity.created(URI.create("/api/trips/" + tripResponse.id()))
                .body(tripResponse);
    }

    @PutMapping("/{tripId}")
    @Operation(summary = "Update a scheduled trip while preserving confirmed booked seats")
    public TripResponse update(@PathVariable Long tripId, @Valid @RequestBody TripRequest tripRequest) {
        return tripService.update(tripId, tripRequest);
    }

    @DeleteMapping("/{tripId}")
    @Operation(summary = "Soft cancel a trip", description = "Phase 1: confirmed bookings cause 409. "
            + "No refunds or booking cancellation. Repeated cancellation returns the cancelled trip.")
    public TripResponse cancel(@PathVariable Long tripId) {
        return tripService.cancel(tripId);
    }
}
