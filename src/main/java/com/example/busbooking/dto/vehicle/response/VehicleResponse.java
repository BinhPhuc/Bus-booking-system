package com.example.busbooking.dto.vehicle.response;

import com.example.busbooking.entity.VehicleEntity;
import com.example.busbooking.enums.VehicleStatus;
import java.time.LocalDateTime;

public record VehicleResponse(
        Long id,
        OperatorDetails operator,
        String licensePlate,
        String vehicleType,
        int seatCapacity,
        VehicleStatus status,
        LocalDateTime createdAt) {
    public record OperatorDetails(Long id, String name) {}

    public static VehicleResponse from(VehicleEntity vehicle) {
        return new VehicleResponse(vehicle.getId(),
                new OperatorDetails(vehicle.getOperator().getId(), vehicle.getOperator().getName()),
                vehicle.getLicensePlate(), vehicle.getVehicleType(), vehicle.getSeatCapacity(),
                vehicle.getStatus(), vehicle.getCreatedAt());
    }
}
