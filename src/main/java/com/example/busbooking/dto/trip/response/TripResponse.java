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

    public static TripResponse from(TripEntity tripEntity) {
        var routeEntity = tripEntity.getRoute();
        var vehicleEntity = tripEntity.getVehicle();
        var routeDetails = new RouteDetails(routeEntity.getOrigin().getName(), routeEntity.getDestination().getName(),
                routeEntity.getEstimatedDurationMinutes());
        var vehicleDetails = new VehicleDetails(vehicleEntity.getVehicleType(), vehicleEntity.getSeatCapacity(),
                vehicleEntity.getOperator().getName());

        return new TripResponse(tripEntity.getId(), routeEntity.getId(), vehicleEntity.getId(), routeDetails,
                vehicleDetails, routeDetails.origin(), routeDetails.destination(), vehicleDetails.vehicleType(),
                vehicleDetails.operatorName(), tripEntity.getDepartureTime(), tripEntity.getArrivalTime(),
                tripEntity.getPrice(), tripEntity.getAvailableSeats(), tripEntity.getStatus());
    }
}
