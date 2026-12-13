package com.example.busbooking.dto.route.response;

import com.example.busbooking.dto.location.response.LocationResponse;
import com.example.busbooking.entity.RouteEntity;
import com.example.busbooking.enums.RouteStatus;

public record RouteResponse(
        Long id,
        LocationResponse origin,
        LocationResponse destination,
        int estimatedDurationMinutes,
        RouteStatus status) {
    public static RouteResponse from(RouteEntity routeEntity) {
        return new RouteResponse(routeEntity.getId(), LocationResponse.from(routeEntity.getOrigin()),
                LocationResponse.from(routeEntity.getDestination()),
                routeEntity.getEstimatedDurationMinutes(), routeEntity.getStatus());
    }
}
