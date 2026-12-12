package com.example.busbooking.controller;

import com.example.busbooking.cache.TripSearchCache;
import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.trip.response.TripResponse;
import com.example.busbooking.service.TripService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;

@RestController
@RequestMapping("/api/trips")
public class TripController {

    private final TripService tripService;
    private final TripSearchCache tripSearchCache;

    public TripController(TripService tripService, TripSearchCache tripSearchCache) {
        this.tripService = tripService;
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
                        .map(TripResponse::from)));
    }

    @GetMapping("/{tripId}")
    public ResponseEntity<TripResponse> getTripById(@PathVariable Long tripId) {
        return ResponseEntity.ok(TripResponse.from(tripService.getTripById(tripId)));
    }
}
