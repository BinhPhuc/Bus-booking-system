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
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RouteService {
    private final RouteRepository routeRepository;
    private final LocationRepository locationRepository;

    @Transactional(readOnly = true)
    public Page<RouteResponse> search(Long originId, Long destinationId, RouteStatus status, Pageable pageable) {
        requireOptionalPositive(originId, "originId");
        requireOptionalPositive(destinationId, "destinationId");
        return routeRepository.search(originId, destinationId, status, pageable).map(RouteResponse::from);
    }

    @Transactional
    public RouteResponse create(RouteRequest routeRequest) {
        validate(routeRequest);
        LocationEntity origin = location(routeRequest.originId());
        LocationEntity destination = location(routeRequest.destinationId());
        if (routeRepository.existsByOriginIdAndDestinationId(routeRequest.originId(), routeRequest.destinationId())) {
            throw new DuplicateRouteException();
        }
        return save(new RouteEntity(origin, destination, routeRequest.estimatedDurationMinutes(), RouteStatus.ACTIVE));
    }

    @Transactional
    public RouteResponse update(Long routeId, RouteRequest routeRequest) {
        if (routeId == null || routeId <= 0) {
            throw new ResourceNotFoundException("Route not found with id: " + routeId);
        }
        RouteEntity routeEntity = routeRepository.findByIdForUpdate(routeId)
                .orElseThrow(() -> new ResourceNotFoundException("Route not found with id: " + routeId));
        if (routeRequest == null || routeRequest.status() == null) {
            throw new BusinessException("status is required");
        }
        validate(routeRequest);
        LocationEntity origin = location(routeRequest.originId());
        LocationEntity destination = location(routeRequest.destinationId());
        boolean endpointsChanged = !routeEntity.getOrigin().getId().equals(routeRequest.originId())
                || !routeEntity.getDestination().getId().equals(routeRequest.destinationId());
        if (endpointsChanged && routeRepository.hasAnyTrips(routeId)) {
            throw new RouteEndpointsLockedException();
        }
        if (routeRepository.existsEndpointsExcluding(
                routeRequest.originId(), routeRequest.destinationId(), routeId)) {
            throw new DuplicateRouteException();
        }
        if (routeEntity.getStatus() == RouteStatus.ACTIVE && routeRequest.status() == RouteStatus.INACTIVE
                && routeRepository.hasOperationalTrips(routeId)) {
            throw new RouteInUseException();
        }
        routeEntity.updateDetails(origin, destination, routeRequest.estimatedDurationMinutes(), routeRequest.status());
        return save(routeEntity);
    }

    private void validate(RouteRequest routeRequest) {
        if (routeRequest == null) throw new BusinessException("Route data is required");
        if (routeRequest.originId() == null || routeRequest.originId() <= 0) {
            throw new BusinessException("originId must be a positive number");
        }
        if (routeRequest.destinationId() == null || routeRequest.destinationId() <= 0) {
            throw new BusinessException("destinationId must be a positive number");
        }
        if (routeRequest.originId().equals(routeRequest.destinationId())) {
            throw new BusinessException("originId and destinationId must be different");
        }
        if (routeRequest.estimatedDurationMinutes() == null || routeRequest.estimatedDurationMinutes() <= 0) {
            throw new BusinessException("estimatedDurationMinutes must be positive");
        }
    }

    private LocationEntity location(Long id) {
        return locationRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Location not found with id: " + id));
    }

    private RouteResponse save(RouteEntity routeEntity) {
        try {
            return RouteResponse.from(routeRepository.saveAndFlush(routeEntity));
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
