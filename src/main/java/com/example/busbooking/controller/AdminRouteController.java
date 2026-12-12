package com.example.busbooking.controller;

import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.route.request.CreateRouteRequest;
import com.example.busbooking.dto.route.request.RouteRequest;
import com.example.busbooking.dto.route.response.RouteResponse;
import com.example.busbooking.enums.RouteStatus;
import com.example.busbooking.service.RouteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;

@RestController
@RequestMapping("/api/admin/routes")
@SecurityRequirement(name = "bearerAuth")
public class AdminRouteController {
    private final RouteService service;

    public AdminRouteController(RouteService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List routes with optional endpoint and status filters")
    public PageResponse<RouteResponse> list(
            @RequestParam(required = false) Long originId,
            @RequestParam(required = false) Long destinationId,
            @RequestParam(required = false) RouteStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int limit) {
        return PageResponse.from(service.search(originId, destinationId, status, PageResponse.request(page, limit)));
    }

    @PostMapping
    @Operation(summary = "Create an active transport route")
    public ResponseEntity<RouteResponse> create(@Valid @RequestBody CreateRouteRequest request) {
        RouteResponse response = service.create(request.toRouteRequest());
        return ResponseEntity.created(URI.create("/api/admin/routes/" + response.id())).body(response);
    }

    @PutMapping("/{routeId}")
    @Operation(summary = "Replace a transport route")
    public RouteResponse update(@PathVariable Long routeId, @Valid @RequestBody RouteRequest request) {
        return service.update(routeId, request);
    }
}
