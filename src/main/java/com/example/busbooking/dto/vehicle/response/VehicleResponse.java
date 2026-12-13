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

    public static VehicleResponse from(VehicleEntity vehicleEntity) {
        return new VehicleResponse(vehicleEntity.getId(),
                new OperatorDetails(vehicleEntity.getOperator().getId(), vehicleEntity.getOperator().getName()),
                vehicleEntity.getLicensePlate(), vehicleEntity.getVehicleType(), vehicleEntity.getSeatCapacity(),
                vehicleEntity.getStatus(), vehicleEntity.getCreatedAt());
    }
}
