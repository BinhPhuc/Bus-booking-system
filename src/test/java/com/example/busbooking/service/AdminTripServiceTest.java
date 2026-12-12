package com.example.busbooking.service;

import com.example.busbooking.business.port.repository.BookingRepository;
import com.example.busbooking.business.port.repository.TripRepository;
import com.example.busbooking.domain.model.Trip;
import com.example.busbooking.dto.trip.request.TripRequest;
import com.example.busbooking.entity.LocationEntity;
import com.example.busbooking.entity.OperatorEntity;
import com.example.busbooking.entity.RouteEntity;
import com.example.busbooking.entity.VehicleEntity;
import com.example.busbooking.enums.OperatorStatus;
import com.example.busbooking.enums.RouteStatus;
import com.example.busbooking.enums.TripStatus;
import com.example.busbooking.enums.VehicleStatus;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.exception.TripConflictException;
import com.example.busbooking.repository.RouteRepository;
import com.example.busbooking.repository.VehicleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AdminTripServiceTest {

    private static final PageRequest PAGE = PageRequest.of(1, 10);
    @Mock TripRepository trips;
    @Mock RouteRepository routes;
    @Mock VehicleRepository vehicles;
    @Mock BookingRepository bookings;
    @InjectMocks TripService service;
    final LocalDateTime departure = LocalDateTime.of(2026, 11, 10, 8, 0);

    TripRequest request() {
        return new TripRequest(1L, 2L, departure, departure.plusHours(2), new BigDecimal("150000"));
    }

    RouteEntity route(RouteStatus status) {
        return new RouteEntity(new LocationEntity("Origin", "Province", "Address"),
                new LocationEntity("Destination", "Province", "Address"), 120, status);
    }

    VehicleEntity vehicle(VehicleStatus status) {
        OperatorEntity operator = new OperatorEntity("Operator", "Address", "0901234567",
                "operator@example.com", OperatorStatus.ACTIVE);
        return new VehicleEntity(operator, "51A12345", "SLEEPER", 30, status);
    }

    void activeReferences() {
        when(routes.findByIdForUpdate(1L)).thenReturn(Optional.of(route(RouteStatus.ACTIVE)));
        when(vehicles.findByIdForUpdate(2L)).thenReturn(Optional.of(vehicle(VehicleStatus.ACTIVE)));
    }

    @Test void createInitializesScheduledTripAndVehicleCapacity() {
        activeReferences();
        when(trips.save(any())).thenAnswer(call -> call.getArgument(0));
        Trip trip = service.create(request());
        assertThat(trip.getId()).isNull();
        assertThat(trip.getAvailableSeats()).isEqualTo(30);
        assertThat(trip.getStatus()).isEqualTo(TripStatus.SCHEDULED);
        assertThat(trip.getPrice()).isEqualByComparingTo("150000");
    }

    @Test void createRejectsMissingRoute() {
        assertThatThrownBy(() -> service.create(request())).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(vehicles, trips);
    }

    @Test void createRejectsMissingVehicle() {
        when(routes.findByIdForUpdate(1L)).thenReturn(Optional.of(route(RouteStatus.ACTIVE)));
        assertThatThrownBy(() -> service.create(request())).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(trips);
    }

    @Test void createRejectsInactiveRoute() {
        when(routes.findByIdForUpdate(1L)).thenReturn(Optional.of(route(RouteStatus.INACTIVE)));
        when(vehicles.findByIdForUpdate(2L)).thenReturn(Optional.of(vehicle(VehicleStatus.ACTIVE)));
        assertThatThrownBy(() -> service.create(request())).isInstanceOf(BusinessException.class);
        verifyNoInteractions(trips);
    }

    @Test void createRejectsIneligibleVehicles() {
        when(routes.findByIdForUpdate(1L)).thenReturn(Optional.of(route(RouteStatus.ACTIVE)));
        for (VehicleStatus status : new VehicleStatus[]{VehicleStatus.INACTIVE, VehicleStatus.MAINTENANCE}) {
            when(vehicles.findByIdForUpdate(2L)).thenReturn(Optional.of(vehicle(status)));
            assertThatThrownBy(() -> service.create(request())).isInstanceOf(BusinessException.class);
        }
        verifyNoInteractions(trips);
    }

    @Test void createRejectsInvalidTimesAndPricesBeforePersistence() {
        for (BigDecimal price : new BigDecimal[]{null, new BigDecimal("-1"), new BigDecimal("1.001"), new BigDecimal("10000000000")}) {
            assertThatThrownBy(() -> service.create(new TripRequest(1L, 2L, departure,
                    departure.plusHours(1), price))).isInstanceOf(BusinessException.class);
        }
        for (LocalDateTime arrival : new LocalDateTime[]{null, departure, departure.minusSeconds(1)}) {
            assertThatThrownBy(() -> service.create(new TripRequest(1L, 2L, departure,
                    arrival, BigDecimal.ZERO))).isInstanceOf(BusinessException.class);
        }
        verifyNoInteractions(routes, vehicles, trips);
    }

    @Test void listDelegatesAdminFilters() {
        service.listForAdmin(1L, TripStatus.CANCELLED, departure.toLocalDate(), PAGE);
        verify(trips).findForAdmin(1L, TripStatus.CANCELLED, departure.toLocalDate(), PAGE);
    }

    Trip existing(Long vehicleId, TripStatus status) {
        return new Trip(3L, 1L, vehicleId, departure, departure.plusHours(2),
                new BigDecimal("100000"), 7, status);
    }

    @Test void updateSameVehiclePreservesAvailableSeats() {
        activeReferences();
        when(trips.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(2L, TripStatus.SCHEDULED)));
        when(trips.save(any())).thenAnswer(call -> call.getArgument(0));
        Trip updated = service.update(3L, request());
        assertThat(updated.getAvailableSeats()).isEqualTo(7);
        assertThat(updated.getPrice()).isEqualByComparingTo("150000");
        verifyNoInteractions(bookings);
    }

    @Test void vehicleChangeSubtractsConfirmedSeatsUnderTripLock() {
        activeReferences();
        when(trips.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(4L, TripStatus.SCHEDULED)));
        when(bookings.countConfirmedSeats(3L)).thenReturn(15L);
        when(trips.save(any())).thenAnswer(call -> call.getArgument(0));
        assertThat(service.update(3L, request()).getAvailableSeats()).isEqualTo(15);
        var order = inOrder(trips, routes, vehicles, bookings);
        order.verify(trips).findByIdForUpdate(3L);
        order.verify(routes).findByIdForUpdate(1L);
        order.verify(vehicles).findByIdForUpdate(2L);
        order.verify(bookings).countConfirmedSeats(3L);
        order.verify(trips).save(any());
    }

    @Test void vehicleChangeRejectsInsufficientCapacityWithoutSaving() {
        activeReferences();
        when(trips.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(4L, TripStatus.SCHEDULED)));
        when(bookings.countConfirmedSeats(3L)).thenReturn(31L);
        assertThatThrownBy(() -> service.update(3L, request())).isInstanceOf(TripConflictException.class);
        verify(trips, never()).save(any());
    }

    @Test void updateMissingTripIs404BeforeReferenceLookups() {
        assertThatThrownBy(() -> service.update(3L, request())).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(routes, vehicles, bookings);
    }

    @Test void updateRejectsEveryNonScheduledState() {
        for (TripStatus status : new TripStatus[]{TripStatus.CANCELLED, TripStatus.COMPLETED, TripStatus.IN_PROGRESS}) {
            when(trips.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(2L, status)));
            assertThatThrownBy(() -> service.update(3L, request())).isInstanceOf(TripConflictException.class);
        }
        verify(trips, never()).save(any());
        verifyNoInteractions(routes, vehicles, bookings);
    }

    @Test void cancelWithoutConfirmedBookingsSoftCancelsAndPreservesSeats() {
        when(trips.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(2L, TripStatus.SCHEDULED)));
        when(trips.save(any())).thenAnswer(call -> call.getArgument(0));
        Trip cancelled = service.cancel(3L);
        assertThat(cancelled.getStatus()).isEqualTo(TripStatus.CANCELLED);
        assertThat(cancelled.getAvailableSeats()).isEqualTo(7);
        verifyNoInteractions(routes, vehicles);
        var order = inOrder(trips, bookings);
        order.verify(trips).findByIdForUpdate(3L);
        order.verify(bookings).countConfirmedSeats(3L);
        order.verify(trips).save(any());
    }

    @Test void cancelWithConfirmedBookingsConflictsWithoutSaving() {
        when(trips.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(2L, TripStatus.SCHEDULED)));
        when(bookings.countConfirmedSeats(3L)).thenReturn(1L);
        assertThatThrownBy(() -> service.cancel(3L)).isInstanceOf(TripConflictException.class);
        verify(trips, never()).save(any());
    }

    @Test void repeatedCancellationReturnsCurrentTripWithoutSaving() {
        Trip current = existing(2L, TripStatus.CANCELLED);
        when(trips.findByIdForUpdate(3L)).thenReturn(Optional.of(current));
        assertThat(service.cancel(3L)).isSameAs(current);
        verify(trips, never()).save(any());
        verifyNoInteractions(bookings);
    }

    @Test void cancelMissingTripIs404() {
        assertThatThrownBy(() -> service.cancel(3L)).isInstanceOf(ResourceNotFoundException.class);
        verifyNoInteractions(bookings);
    }

    @Test void cancelRejectsStartedAndCompletedTrips() {
        for (TripStatus status : new TripStatus[]{TripStatus.IN_PROGRESS, TripStatus.COMPLETED}) {
            when(trips.findByIdForUpdate(3L)).thenReturn(Optional.of(existing(2L, status)));
            assertThatThrownBy(() -> service.cancel(3L)).isInstanceOf(TripConflictException.class);
        }
        verify(trips, never()).save(any());
    }
}
