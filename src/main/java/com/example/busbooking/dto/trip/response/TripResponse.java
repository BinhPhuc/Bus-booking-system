package com.example.busbooking.dto.trip.response;

import com.example.busbooking.domain.model.RouteSummary;
import com.example.busbooking.domain.model.Trip;
import com.example.busbooking.domain.model.VehicleSummary;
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

    public static TripResponse from(Trip trip) {
        if (trip == null) {
            return null;
        }

        return new TripResponse(
                trip.getId(),
                trip.getRouteId(),
                trip.getVehicleId(),
                toRouteDetails(trip.getRoute()),
                toVehicleDetails(trip.getVehicle()),
                trip.getRoute() == null ? null : trip.getRoute().origin(),
                trip.getRoute() == null ? null : trip.getRoute().destination(),
                trip.getVehicle() == null ? null : trip.getVehicle().vehicleType(),
                trip.getVehicle() == null ? null : trip.getVehicle().operatorName(),
                trip.getDepartureTime(),
                trip.getArrivalTime(),
                trip.getPrice(),
                trip.getAvailableSeats(),
                trip.getStatus()
        );
    }

    private static RouteDetails toRouteDetails(RouteSummary route) {
        return route == null ? null : new RouteDetails(
                route.origin(), route.destination(), route.estimatedDurationMinutes());
    }

    private static VehicleDetails toVehicleDetails(VehicleSummary vehicle) {
        return vehicle == null ? null : new VehicleDetails(
                vehicle.vehicleType(), vehicle.seatCapacity(), vehicle.operatorName());
    }
}
