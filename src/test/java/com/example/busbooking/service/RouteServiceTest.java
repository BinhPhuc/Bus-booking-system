package com.example.busbooking.service;

import com.example.busbooking.dto.location.response.LocationResponse;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RouteServiceTest {

    private static final PageRequest PAGE = PageRequest.of(1, 10);
    @Mock RouteRepository routes;
    @Mock LocationRepository locations;
    RouteService service;
    LocationResponse origin = new LocationResponse(1L, "Origin", "Province A", "Address A");
    LocationResponse destination = new LocationResponse(2L, "Destination", "Province B", "Address B");

    @BeforeEach void setUp() {
        service = new RouteService(routes, locations);
    }

    RouteRequest request(Long originId, Long destinationId, Integer duration, RouteStatus status) {
        return new RouteRequest(originId, destinationId, duration, status);
    }

    void locationsExist() {
        givenLocation(origin);
        givenLocation(destination);
    }

    private LocationEntity entity(LocationResponse location) {
        LocationEntity entity = new LocationEntity(location.name(), location.province(), location.address());
        ReflectionTestUtils.setField(entity, "id", location.id());
        return entity;
    }

    private void givenLocation(LocationResponse location) {
        when(locations.findById(location.id())).thenReturn(Optional.of(entity(location)));
    }

    RouteEntity current(RouteStatus status) {
        return new RouteEntity(entity(origin), entity(destination), 120, status);
    }

    @Test void createDefaultsToActiveAndPersistsCompleteRoute() {
        locationsExist();
        when(routes.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        RouteResponse created = service.create(request(1L, 2L, 90, null));
        assertThat(created.status()).isEqualTo(RouteStatus.ACTIVE);
        assertThat(created.estimatedDurationMinutes()).isEqualTo(90);
        assertThat(created.origin()).isEqualTo(origin);
        verify(routes).existsByOriginIdAndDestinationId(1L, 2L);
    }

    @Test void createRejectsDuplicateAndAllowsReverseDirection() {
        locationsExist();
        when(routes.existsByOriginIdAndDestinationId(1L, 2L)).thenReturn(true);
        assertThatThrownBy(() -> service.create(request(1L, 2L, 90, null)))
                .isInstanceOf(DuplicateRouteException.class);
        verify(routes, never()).saveAndFlush(any());
    }

    @Test void rejectsSameEndpointInvalidDurationAndMissingLocation() {
        assertThatThrownBy(() -> service.create(request(1L, 1L, 90, null)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> service.create(request(1L, 2L, 0, null)))
                .isInstanceOf(BusinessException.class);
        givenLocation(origin);
        assertThatThrownBy(() -> service.create(request(1L, 2L, 90, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test void updateAllowsDurationAndStatusWhenEndpointsStayTheSame() {
        locationsExist();
        when(routes.findByIdForUpdate(7L)).thenReturn(Optional.of(current(RouteStatus.INACTIVE)));
        when(routes.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        RouteResponse updated = service.update(7L, request(1L, 2L, 180, RouteStatus.ACTIVE));
        assertThat(updated.estimatedDurationMinutes()).isEqualTo(180);
        assertThat(updated.status()).isEqualTo(RouteStatus.ACTIVE);
        verify(routes, never()).hasAnyTrips(7L);
    }

    @Test void endpointChangeIsBlockedAfterAnyTrip() {
        LocationResponse replacement = new LocationResponse(3L, "Other", "Province", "Address");
        when(routes.findByIdForUpdate(7L)).thenReturn(Optional.of(current(RouteStatus.ACTIVE)));
        givenLocation(replacement);
        givenLocation(destination);
        when(routes.hasAnyTrips(7L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(7L, request(3L, 2L, 120, RouteStatus.ACTIVE)))
                .isInstanceOf(RouteEndpointsLockedException.class);
        verify(routes, never()).saveAndFlush(any());
    }

    @Test void endpointChangeIsAllowedBeforeFirstTrip() {
        LocationResponse replacement = new LocationResponse(3L, "Other", "Province", "Address");
        when(routes.findByIdForUpdate(7L)).thenReturn(Optional.of(current(RouteStatus.ACTIVE)));
        givenLocation(replacement);
        givenLocation(destination);
        when(routes.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        assertThat(service.update(7L, request(3L, 2L, 120, RouteStatus.ACTIVE)).origin()).isEqualTo(replacement);
        verify(routes).hasAnyTrips(7L);
    }

    @Test void deactivationIsBlockedOnlyByOperationalTrips() {
        locationsExist();
        when(routes.findByIdForUpdate(7L)).thenReturn(Optional.of(current(RouteStatus.ACTIVE)));
        when(routes.hasOperationalTrips(7L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(7L, request(1L, 2L, 120, RouteStatus.INACTIVE)))
                .isInstanceOf(RouteInUseException.class);
        verify(routes, never()).saveAndFlush(any());
    }

    @Test void deactivationWithHistoricalTripsIsAllowed() {
        locationsExist();
        when(routes.findByIdForUpdate(7L)).thenReturn(Optional.of(current(RouteStatus.ACTIVE)));
        when(routes.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        assertThat(service.update(7L, request(1L, 2L, 120, RouteStatus.INACTIVE)).status())
                .isEqualTo(RouteStatus.INACTIVE);
    }

    @Test void searchValidatesIdsAndDelegatesFilters() {
        when(routes.search(1L, 2L, RouteStatus.ACTIVE, PAGE)).thenReturn(Page.empty(PAGE));
        service.search(1L, 2L, RouteStatus.ACTIVE, PAGE);
        verify(routes).search(1L, 2L, RouteStatus.ACTIVE, PAGE);
        assertThatThrownBy(() -> service.search(0L, null, null, PAGE)).isInstanceOf(BusinessException.class);
    }
}
