package com.example.busbooking.service;

import com.example.busbooking.dto.trip.request.TripRequest;
import com.example.busbooking.dto.trip.response.TripResponse;
import com.example.busbooking.entity.LocationEntity;
import com.example.busbooking.entity.OperatorEntity;
import com.example.busbooking.entity.RouteEntity;
import com.example.busbooking.entity.TripEntity;
import com.example.busbooking.entity.VehicleEntity;
import com.example.busbooking.enums.OperatorStatus;
import com.example.busbooking.enums.RouteStatus;
import com.example.busbooking.enums.TripStatus;
import com.example.busbooking.enums.VehicleStatus;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.exception.TripConflictException;
import com.example.busbooking.repository.BookingRepository;
import com.example.busbooking.repository.RouteRepository;
import com.example.busbooking.repository.TripRepository;
import com.example.busbooking.repository.VehicleRepository;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminTripServiceTest {

    private static final PageRequest PAGE = PageRequest.of(1, 10);
    @Mock TripRepository tripRepository;
    @Mock RouteRepository routeRepository;
    @Mock VehicleRepository vehicleRepository;
    @Mock BookingRepository bookingRepository;
    @InjectMocks TripService tripService;
    final LocalDateTime departure = LocalDateTime.of(2026, 11, 10, 8, 0);

    TripRequest request() {
        return new TripRequest(1L, 2L, departure, departure.plusHours(2), new BigDecimal("150000"));
    }

    RouteEntity route(RouteStatus status) {
        return new RouteEntity(new LocationEntity("Origin", "Province", "Address"),
                new LocationEntity("Destination", "Province", "Address"), 120, status);
    }

    VehicleEntity vehicle(VehicleStatus status) {
        OperatorEntity operatorEntity = new OperatorEntity("Operator", "Address", "0901234567",
                "operator@example.com", OperatorStatus.ACTIVE);
        var vehicleEntity = new VehicleEntity(operatorEntity, "51A12345", "SLEEPER", 30, status);
        ReflectionTestUtils.setField(vehicleEntity, "id", 2L);
        return vehicleEntity;
    }

    void activeReferences() {
        when(routeRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(route(RouteStatus.ACTIVE)));
        when(vehicleRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(vehicle(VehicleStatus.ACTIVE)));
    }

    @Test void createInitializesScheduledTripAndVehicleCapacity() {
        activeReferences();
        when(tripRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        TripResponse tripResponse = tripService.create(request());
        assertThat(tripResponse.id()).isNull();
        assertThat(tripResponse.availableSeats()).isEqualTo(30);
        assertThat(tripResponse.status()).isEqualTo(TripStatus.SCHEDULED);
        assertThat(tripResponse.price()).isEqualByComparingTo("150000");
    }

    @Test void createRejectsMissingRoute() {
        assertThatThrownBy(() -> tripService.create(request())).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(vehicleRepository, tripRepository);
    }

    @Test void createRejectsMissingVehicle() {
        when(routeRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(route(RouteStatus.ACTIVE)));
        assertThatThrownBy(() -> tripService.create(request())).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(tripRepository);
    }

    @Test void createRejectsInactiveRoute() {
        when(routeRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(route(RouteStatus.INACTIVE)));
        when(vehicleRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(vehicle(VehicleStatus.ACTIVE)));
        assertThatThrownBy(() -> tripService.create(request())).isInstanceOf(BusinessException.class);
        verifyNoInteractions(tripRepository);
    }

    @Test void createRejectsIneligibleVehicles() {
        when(routeRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(route(RouteStatus.ACTIVE)));
        for (VehicleStatus status : new VehicleStatus[]{VehicleStatus.INACTIVE, VehicleStatus.MAINTENANCE}) {
            when(vehicleRepository.findByIdForUpdate(2L)).thenReturn(Optional.of(vehicle(status)));
            assertThatThrownBy(() -> tripService.create(request())).isInstanceOf(BusinessException.class);
        }
        verifyNoInteractions(tripRepository);
    }

    @Test void createRejectsInvalidTimesAndPricesBeforePersistence() {
        for (BigDecimal price : new BigDecimal[]{null, new BigDecimal("-1"), new BigDecimal("1.001"), new BigDecimal("10000000000")}) {
            assertThatThrownBy(() -> tripService.create(new TripRequest(1L, 2L, departure,
                    departure.plusHours(1), price))).isInstanceOf(BusinessException.class);
        }
        for (LocalDateTime arrival : new LocalDateTime[]{null, departure, departure.minusSeconds(1)}) {
            assertThatThrownBy(() -> tripService.create(new TripRequest(1L, 2L, departure,
                    arrival, BigDecimal.ZERO))).isInstanceOf(BusinessException.class);
        }
        verifyNoInteractions(routeRepository, vehicleRepository, tripRepository);
    }

    @Test void listDelegatesAdminFilters() {
        var start = departure.toLocalDate().atStartOfDay();
        when(tripRepository.findForAdmin(1L, TripStatus.CANCELLED, start, start.plusDays(1), PAGE))
                .thenReturn(Page.empty(PAGE));
        tripService.listForAdmin(1L, TripStatus.CANCELLED, departure.toLocalDate(), PAGE);
        verify(tripRepository).findForAdmin(1L, TripStatus.CANCELLED, start, start.plusDays(1), PAGE);
    }

    TripEntity existing(Long vehicleId, TripStatus status) {
        var vehicleEntity = vehicle(VehicleStatus.ACTIVE);
        ReflectionTestUtils.setField(vehicleEntity, "id", vehicleId);
        var tripEntity = new TripEntity();
        ReflectionTestUtils.setField(tripEntity, "id", 3L);
        tripEntity.updateDetails(route(RouteStatus.ACTIVE), vehicleEntity, departure, departure.plusHours(2),
                new BigDecimal("100000"), 7, status);
        return tripEntity;
    }

    @Test void updateSameVehiclePreservesAvailableSeats() {
        activeReferences();
        when(tripRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(2L, TripStatus.SCHEDULED)));
        when(tripRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        TripResponse updated = tripService.update(3L, request());
        assertThat(updated.availableSeats()).isEqualTo(7);
        assertThat(updated.price()).isEqualByComparingTo("150000");
        verifyNoInteractions(bookingRepository);
    }

    @Test void vehicleChangeSubtractsConfirmedSeatsUnderTripLock() {
        activeReferences();
        when(tripRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(4L, TripStatus.SCHEDULED)));
        when(bookingRepository.countConfirmedSeats(3L)).thenReturn(15L);
        when(tripRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        assertThat(tripService.update(3L, request()).availableSeats()).isEqualTo(15);
        var order = inOrder(tripRepository, routeRepository, vehicleRepository, bookingRepository);
        order.verify(tripRepository).findByIdForUpdate(3L);
        order.verify(routeRepository).findByIdForUpdate(1L);
        order.verify(vehicleRepository).findByIdForUpdate(2L);
        order.verify(bookingRepository).countConfirmedSeats(3L);
        order.verify(tripRepository).saveAndFlush(any());
    }

    @Test void vehicleChangeRejectsInsufficientCapacityWithoutSaving() {
        activeReferences();
        when(tripRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(4L, TripStatus.SCHEDULED)));
        when(bookingRepository.countConfirmedSeats(3L)).thenReturn(31L);
        assertThatThrownBy(() -> tripService.update(3L, request())).isInstanceOf(TripConflictException.class);
        verify(tripRepository, never()).saveAndFlush(any());
    }

    @Test void updateMissingTripIs404BeforeReferenceLookups() {
        assertThatThrownBy(() -> tripService.update(3L, request())).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(routeRepository, vehicleRepository, bookingRepository);
    }

    @Test void updateRejectsEveryNonScheduledState() {
        for (TripStatus status : new TripStatus[]{TripStatus.CANCELLED, TripStatus.COMPLETED, TripStatus.IN_PROGRESS}) {
            when(tripRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(2L, status)));
            assertThatThrownBy(() -> tripService.update(3L, request())).isInstanceOf(TripConflictException.class);
        }
        verify(tripRepository, never()).saveAndFlush(any());
        verifyNoInteractions(routeRepository, vehicleRepository, bookingRepository);
    }

    @Test void cancelWithoutConfirmedBookingsSoftCancelsAndPreservesSeats() {
        when(tripRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(2L, TripStatus.SCHEDULED)));
        when(tripRepository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        TripResponse cancelled = tripService.cancel(3L);
        assertThat(cancelled.status()).isEqualTo(TripStatus.CANCELLED);
        assertThat(cancelled.availableSeats()).isEqualTo(7);
        verifyNoInteractions(routeRepository, vehicleRepository);
        var order = inOrder(tripRepository, bookingRepository);
        order.verify(tripRepository).findByIdForUpdate(3L);
        order.verify(bookingRepository).countConfirmedSeats(3L);
        order.verify(tripRepository).saveAndFlush(any());
    }

    @Test void cancelWithConfirmedBookingsConflictsWithoutSaving() {
        when(tripRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(2L, TripStatus.SCHEDULED)));
        when(bookingRepository.countConfirmedSeats(3L)).thenReturn(1L);
        assertThatThrownBy(() -> tripService.cancel(3L)).isInstanceOf(TripConflictException.class);
        verify(tripRepository, never()).saveAndFlush(any());
    }

    @Test void repeatedCancellationReturnsCurrentTripWithoutSaving() {
        TripEntity current = existing(2L, TripStatus.CANCELLED);
        when(tripRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(current));
        assertThat(tripService.cancel(3L)).isEqualTo(TripResponse.from(current));
        verify(tripRepository, never()).saveAndFlush(any());
        verifyNoInteractions(bookingRepository);
    }

    @Test void cancelMissingTripIs404() {
        assertThatThrownBy(() -> tripService.cancel(3L)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(bookingRepository);
    }

    @Test void cancelRejectsStartedAndCompletedTrips() {
        for (TripStatus status : new TripStatus[]{TripStatus.IN_PROGRESS, TripStatus.COMPLETED}) {
            when(tripRepository.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(2L, status)));
            assertThatThrownBy(() -> tripService.cancel(3L)).isInstanceOf(TripConflictException.class);
        }
        verify(tripRepository, never()).saveAndFlush(any());
    }
}
