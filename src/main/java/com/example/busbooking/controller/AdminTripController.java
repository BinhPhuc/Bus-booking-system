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
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/admin/trips")
@SecurityRequirement(name = "bearerAuth")
public class AdminTripController {
    private final TripService service;

    public AdminTripController(TripService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List trips in all states with optional admin filters")
    public PageResponse<TripResponse> list(
            @RequestParam(required = false) Long routeId,
            @RequestParam(required = false) TripStatus status,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate departureDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return PageResponse.from(service.listForAdmin(routeId, status, departureDate, PageResponse.request(page, limit))
                .map(TripResponse::from));
    }

    @PostMapping
    @Operation(summary = "Create a scheduled trip using the vehicle capacity")
    @ApiResponse(responseCode = "201", description = "Scheduled trip created")
    public ResponseEntity<TripResponse> create(@Valid @RequestBody TripRequest request) {
        var response = TripResponse.from(service.create(request));
        return ResponseEntity.created(URI.create("/api/trips/" + response.id())).body(response);
    }

    @PutMapping("/{tripId}")
    @Operation(summary = "Update a scheduled trip while preserving confirmed booked seats")
    public TripResponse update(@PathVariable Long tripId, @Valid @RequestBody TripRequest request) {
        return TripResponse.from(service.update(tripId, request));
    }

    @DeleteMapping("/{tripId}")
    @Operation(summary = "Soft cancel a trip", description = "Phase 1: confirmed bookings cause 409. "
            + "No refunds or booking cancellation. Repeated cancellation returns the cancelled trip.")
    public TripResponse cancel(@PathVariable Long tripId) {
        return TripResponse.from(service.cancel(tripId));
    }
}
