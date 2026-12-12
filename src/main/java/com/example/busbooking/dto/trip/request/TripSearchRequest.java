package com.example.busbooking.dto.trip.request;

import java.time.LocalDate;

public record TripSearchRequest(
        Long originId,
        Long destinationId,
        LocalDate departureDate
) {
}
