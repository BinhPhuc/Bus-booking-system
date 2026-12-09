package com.example.busbooking.api.controller;

import com.example.busbooking.api.cache.TripSearchCache;
import com.example.busbooking.api.dto.PageResponse;
import com.example.busbooking.api.dto.trip.TripResponse;
import com.example.busbooking.api.mapper.TripDtoMapper;
import com.example.busbooking.business.service.TripService;
import com.example.busbooking.domain.model.Trip;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/trips")
public class TripController {

    private final TripService tripService;
    private final TripDtoMapper tripDtoMapper;
    private final TripSearchCache tripSearchCache;

    public TripController(
            TripService tripService,
            TripDtoMapper tripDtoMapper,
            TripSearchCache tripSearchCache) {
        this.tripService = tripService;
        this.tripDtoMapper = tripDtoMapper;
        this.tripSearchCache = tripSearchCache;
    }

    @GetMapping
    public PageResponse<TripResponse> searchTrips(
            @RequestParam(required = false) Long originId,
            @RequestParam(required = false) Long destinationId,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate departureDate,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int limit) {

        var requestedPage = PageResponse.request(page, limit);
        return tripSearchCache.get(originId, destinationId, departureDate, requestedPage,
                () -> PageResponse.from(tripService
                        .searchTrips(originId, destinationId, departureDate, requestedPage)
                        .map(tripDtoMapper::toResponse)));
    }

    @GetMapping("/{tripId}")
    public ResponseEntity<TripResponse> getTripById(
            @PathVariable Long tripId) {

        Trip trip = tripService.getTripById(tripId);

        return ResponseEntity.ok(
                tripDtoMapper.toResponse(trip)
        );
    }
}
