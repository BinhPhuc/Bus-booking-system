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
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
@RequestMapping("/api/admin/vehicles")
@SecurityRequirement(name = "bearerAuth")
public class AdminVehicleController {
    private final VehicleService service;

    public AdminVehicleController(VehicleService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List vehicles with optional text, operator and status filters")
    public PageResponse<VehicleResponse> list(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long operatorId,
            @RequestParam(required = false) VehicleStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return PageResponse.from(service.search(q, operatorId, status, PageResponse.request(page, limit)));
    }

    @PostMapping
    @Operation(summary = "Create an active vehicle")
    public ResponseEntity<VehicleResponse> create(@Valid @RequestBody CreateVehicleRequest request) {
        VehicleResponse response = service.create(request.toVehicleRequest());
        return ResponseEntity.created(URI.create("/api/admin/vehicles/" + response.id())).body(response);
    }

    @PutMapping("/{vehicleId}")
    @Operation(summary = "Replace vehicle details and lifecycle status")
    public VehicleResponse update(@PathVariable Long vehicleId, @Valid @RequestBody VehicleRequest request) {
        return service.update(vehicleId, request);
    }
}
