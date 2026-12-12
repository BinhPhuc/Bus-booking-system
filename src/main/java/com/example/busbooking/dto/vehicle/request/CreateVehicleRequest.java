package com.example.busbooking.dto.vehicle.request;

import com.example.busbooking.enums.VehicleStatus;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record CreateVehicleRequest(
        @NotNull @Positive Long operatorId,
        @NotNull @NotBlank String licensePlate,
        @NotNull @NotBlank String vehicleType,
        @NotNull @Positive Integer seatCapacity) {
    @JsonAnySetter
    public void rejectUnknown(String name, Object value) { throw new IllegalArgumentException("Unsupported request field"); }
    public VehicleRequest toVehicleRequest() {
        return new VehicleRequest(operatorId, licensePlate, vehicleType, seatCapacity, VehicleStatus.ACTIVE);
    }
}
