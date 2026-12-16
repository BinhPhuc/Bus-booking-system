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
    @Mock RouteRepository routeRepository;
    @Mock LocationRepository locationRepository;
    RouteService routeService;
    LocationResponse origin = new LocationResponse(1L, "Origin", "Province A", "Address A");
    LocationResponse destination = new LocationResponse(2L, "Destination", "Province B", "Address B");

    @BeforeEach void setUp() {
        routeService = new RouteService(routeRepository, locationRepository);
    }

    RouteRequest request(Long originId, Long destinationId, Integer duration, RouteStatus status) {
        return new RouteRequest(originId, destinationId, duration, status);
    }

    void locationsExist() {
        givenLocation(origin);
        givenLocation(destination);
    }

    private LocationEntity entity(LocationResponse locationResponse) {
        LocationEntity locationEntity = new LocationEntity(locationResponse.name(), locationResponse.province(), locationResponse.address());
        ReflectionTestUtils.setField(locationEntity, "id", locationResponse.id());
        return locationEntity;
    }

    private void givenLocation(LocationResponse locationResponse) {
        when(locationRepository.findById(locationResponse.id())).thenReturn(Optional.of(entity(locationResponse)));
    }

    RouteEntity current(RouteStatus status) {
        return new RouteEntity(entity(origin), entity(destination), 120, status);
    }

    @Test void createDefaultsToActiveAndPersistsCompleteRoute() {
        locationsExist();
        when(routeRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        RouteResponse created = routeService.create(request(1L, 2L, 90, null));
        assertThat(created.status()).isEqualTo(RouteStatus.ACTIVE);
        assertThat(created.estimatedDurationMinutes()).isEqualTo(90);
        assertThat(created.origin()).isEqualTo(origin);
        verify(routeRepository).existsByOriginIdAndDestinationId(1L, 2L);
    }

    @Test void createRejectsDuplicateAndAllowsReverseDirection() {
        locationsExist();
        when(routeRepository.existsByOriginIdAndDestinationId(1L, 2L)).thenReturn(true);
        assertThatThrownBy(() -> routeService.create(request(1L, 2L, 90, null)))
                .isInstanceOf(DuplicateRouteException.class);
        verify(routeRepository, never()).saveAndFlush(any());
    }

    @Test void rejectsSameEndpointInvalidDurationAndMissingLocation() {
        assertThatThrownBy(() -> routeService.create(request(1L, 1L, 90, null)))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> routeService.create(request(1L, 2L, 0, null)))
                .isInstanceOf(BusinessException.class);
        givenLocation(origin);
        assertThatThrownBy(() -> routeService.create(request(1L, 2L, 90, null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test void updateAllowsDurationAndStatusWhenEndpointsStayTheSame() {
        locationsExist();
        when(routeRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current(RouteStatus.INACTIVE)));
        when(routeRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        RouteResponse updated = routeService.update(7L, request(1L, 2L, 180, RouteStatus.ACTIVE));
        assertThat(updated.estimatedDurationMinutes()).isEqualTo(180);
        assertThat(updated.status()).isEqualTo(RouteStatus.ACTIVE);
        verify(routeRepository, never()).hasAnyTrips(7L);
    }

    @Test void endpointChangeIsBlockedAfterAnyTrip() {
        LocationResponse replacement = new LocationResponse(3L, "Other", "Province", "Address");
        when(routeRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current(RouteStatus.ACTIVE)));
        givenLocation(replacement);
        givenLocation(destination);
        when(routeRepository.hasAnyTrips(7L)).thenReturn(true);
        assertThatThrownBy(() -> routeService.update(7L, request(3L, 2L, 120, RouteStatus.ACTIVE)))
                .isInstanceOf(RouteEndpointsLockedException.class);
        verify(routeRepository, never()).saveAndFlush(any());
    }

    @Test void endpointChangeIsAllowedBeforeFirstTrip() {
        LocationResponse replacement = new LocationResponse(3L, "Other", "Province", "Address");
        when(routeRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current(RouteStatus.ACTIVE)));
        givenLocation(replacement);
        givenLocation(destination);
        when(routeRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        assertThat(routeService.update(7L, request(3L, 2L, 120, RouteStatus.ACTIVE)).origin()).isEqualTo(replacement);
        verify(routeRepository).hasAnyTrips(7L);
    }

    @Test void deactivationIsBlockedOnlyByOperationalTrips() {
        locationsExist();
        when(routeRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current(RouteStatus.ACTIVE)));
        when(routeRepository.hasOperationalTrips(7L)).thenReturn(true);
        assertThatThrownBy(() -> routeService.update(7L, request(1L, 2L, 120, RouteStatus.INACTIVE)))
                .isInstanceOf(RouteInUseException.class);
        verify(routeRepository, never()).saveAndFlush(any());
    }

    @Test void deactivationWithHistoricalTripsIsAllowed() {
        locationsExist();
        when(routeRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(current(RouteStatus.ACTIVE)));
        when(routeRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        assertThat(routeService.update(7L, request(1L, 2L, 120, RouteStatus.INACTIVE)).status())
                .isEqualTo(RouteStatus.INACTIVE);
    }

    @Test void searchValidatesIdsAndDelegatesFilters() {
        when(routeRepository.search(1L, 2L, RouteStatus.ACTIVE, PAGE)).thenReturn(Page.empty(PAGE));
        routeService.search(1L, 2L, RouteStatus.ACTIVE, PAGE);
        verify(routeRepository).search(1L, 2L, RouteStatus.ACTIVE, PAGE);
        assertThatThrownBy(() -> routeService.search(0L, null, null, PAGE)).isInstanceOf(BusinessException.class);
    }
}
