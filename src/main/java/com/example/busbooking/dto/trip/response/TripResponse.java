package com.example.busbooking.dto.trip.response;

import com.example.busbooking.entity.TripEntity;
import com.example.busbooking.enums.TripStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record TripResponse(
        Long id,
        Long routeId,
        Long vehicleId,
        RouteDetails route,
        VehicleDetails vehicle,
        String origin,
        String destination,
        String vehicleType,
        String operatorName,
        LocalDateTime departureTime,
        LocalDateTime arrivalTime,
        BigDecimal price,
        int availableSeats,
        TripStatus status
) {
    public record RouteDetails(String origin, String destination, int estimatedDurationMinutes) {}
    public record VehicleDetails(String vehicleType, int seatCapacity, String operatorName) {}

    public static TripResponse from(TripEntity trip) {
        var route = trip.getRoute();
        var vehicle = trip.getVehicle();
        var routeDetails = new RouteDetails(route.getOrigin().getName(), route.getDestination().getName(),
                route.getEstimatedDurationMinutes());
        var vehicleDetails = new VehicleDetails(vehicle.getVehicleType(), vehicle.getSeatCapacity(),
                vehicle.getOperator().getName());

        return new TripResponse(trip.getId(), route.getId(), vehicle.getId(), routeDetails, vehicleDetails,
                routeDetails.origin(), routeDetails.destination(), vehicleDetails.vehicleType(),
                vehicleDetails.operatorName(), trip.getDepartureTime(), trip.getArrivalTime(),
                trip.getPrice(), trip.getAvailableSeats(), trip.getStatus());
    }
}
