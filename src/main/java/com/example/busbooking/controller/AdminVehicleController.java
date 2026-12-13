package com.example.busbooking.controller;

import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.vehicle.request.CreateVehicleRequest;
import com.example.busbooking.dto.vehicle.request.VehicleRequest;
import com.example.busbooking.dto.vehicle.response.VehicleResponse;
import com.example.busbooking.enums.VehicleStatus;
import com.example.busbooking.service.VehicleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
@RequestMapping("/api/admin/vehicles")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class AdminVehicleController {
    private final VehicleService vehicleService;

    @GetMapping
    @Operation(summary = "List vehicles with optional text, operator and status filters")
    public PageResponse<VehicleResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long operatorId,
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return PageResponse.from(vehicleService.search(q, operatorId, status,
                PageResponse.request(page, limit)));
    }

    @PostMapping
    @Operation(summary = "Create an active vehicle")
    public ResponseEntity<VehicleResponse> create(@Valid @RequestBody CreateVehicleRequest createVehicleRequest) {
        VehicleResponse vehicleResponse = vehicleService.create(createVehicleRequest.toVehicleRequest());
        return ResponseEntity.created(URI.create("/api/admin/vehicles/" + vehicleResponse.id()))
                .body(vehicleResponse);
    }

    @PutMapping("/{vehicleId}")
    @Operation(summary = "Replace vehicle details and lifecycle status")
    public VehicleResponse update(@PathVariable Long vehicleId, @Valid @RequestBody VehicleRequest vehicleRequest) {
        return vehicleService.update(vehicleId, vehicleRequest);
    }
}
