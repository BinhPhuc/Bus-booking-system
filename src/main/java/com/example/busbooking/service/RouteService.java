package com.example.busbooking.service;

import com.example.busbooking.dto.route.request.RouteRequest;
import com.example.busbooking.dto.route.response.RouteResponse;
import com.example.busbooking.entity.LocationEntity;
import com.example.busbooking.entity.RouteEntity;
import com.example.busbooking.enums.RouteStatus;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.DuplicateRouteException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.exception.RouteEndpointsLockedException;
import com.example.busbooking.exception.RouteInUseException;
import com.example.busbooking.repository.LocationRepository;
import com.example.busbooking.repository.RouteRepository;
import com.example.busbooking.util.DatabaseConstraints;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RouteService {
    private final RouteRepository routes;
    private final LocationRepository locations;

    public RouteService(RouteRepository routes, LocationRepository locations) {
        this.routes = routes;
        this.locations = locations;
    }

    @Transactional(readOnly = true)
    public Page<RouteResponse> search(Long originId, Long destinationId, RouteStatus status, Pageable pageable) {
        requireOptionalPositive(originId, "originId");
        requireOptionalPositive(destinationId, "destinationId");
        return routes.search(originId, destinationId, status, pageable).map(RouteResponse::from);
    }

    @Transactional
    public RouteResponse create(RouteRequest request) {
        validate(request);
        LocationEntity origin = location(request.originId());
        LocationEntity destination = location(request.destinationId());
        if (routes.existsByOriginIdAndDestinationId(request.originId(), request.destinationId())) {
            throw new DuplicateRouteException();
        }
        return save(new RouteEntity(origin, destination, request.estimatedDurationMinutes(), RouteStatus.ACTIVE));
    }

    @Transactional
    public RouteResponse update(Long routeId, RouteRequest request) {
        if (routeId == null || routeId <= 0) {
            throw new ResourceNotFoundException("Route not found with id: " + routeId);
        }
        RouteEntity route = routes.findByIdForUpdate(routeId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found with id: " + routeId));
        if (request == null || request.status() == null) {
            throw new BusinessException("status is required");
        }
        validate(request);
        LocationEntity origin = location(request.originId());
        LocationEntity destination = location(request.destinationId());
        boolean endpointsChanged = !route.getOrigin().getId().equals(request.originId())
                || !route.getDestination().getId().equals(request.destinationId());
        if (endpointsChanged && routes.hasAnyTrips(routeId)) {
            throw new RouteEndpointsLockedException();
        }
        if (routes.existsEndpointsExcluding(request.originId(), request.destinationId(), routeId)) {
            throw new DuplicateRouteException();
        }
        if (route.getStatus() == RouteStatus.ACTIVE && request.status() == RouteStatus.INACTIVE
                && routes.hasOperationalTrips(routeId)) {
            throw new RouteInUseException();
        }
        route.updateDetails(origin, destination, request.estimatedDurationMinutes(), request.status());
        return save(route);
    }

    private void validate(RouteRequest request) {
        if (request == null) throw new BusinessException("Route data is required");
        if (request.originId() == null || request.originId() <= 0) {
            throw new BusinessException("originId must be a positive number");
        }
        if (request.destinationId() == null || request.destinationId() <= 0) {
            throw new BusinessException("destinationId must be a positive number");
        }
        if (request.originId().equals(request.destinationId())) {
            throw new BusinessException("originId and destinationId must be different");
        }
        if (request.estimatedDurationMinutes() == null || request.estimatedDurationMinutes() <= 0) {
            throw new BusinessException("estimatedDurationMinutes must be positive");
        }
    }

    private LocationEntity location(Long id) {
        return locations.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Location not found with id: " + id));
    }

    private RouteResponse save(RouteEntity route) {
        try {
            return RouteResponse.from(routes.saveAndFlush(route));
        } catch (DataIntegrityViolationException error) {
            if (DatabaseConstraints.isUniqueViolation(error, "uk_routes_origin_destination")) {
                throw new DuplicateRouteException();
            }
            throw error;
        }
    }

    private void requireOptionalPositive(Long id, String field) {
        if (id != null && id <= 0) throw new BusinessException(field + " must be a positive number");
    }
}
