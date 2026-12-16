package com.example.busbooking.service;

import com.example.busbooking.dto.booking.request.BookingRequest;
import com.example.busbooking.dto.booking.response.BookingHistoryResponse;
import com.example.busbooking.dto.booking.response.BookingResponse;
import com.example.busbooking.entity.BookingEntity;
import com.example.busbooking.entity.TripEntity;
import com.example.busbooking.entity.VehicleEntity;
import com.example.busbooking.enums.BookingStatus;
import com.example.busbooking.enums.TripStatus;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.ForbiddenOperationException;
import com.example.busbooking.exception.InsufficientSeatsException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.repository.BookingRepository;
import com.example.busbooking.repository.TripRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    private static final Long USER_ID = 1L;
    private static final Long TRIP_ID = 10L;
    private static final Long BOOKING_ID = 100L;

    @Mock
    private BookingRepository bookingRepository;

    @Mock
    private TripRepository tripRepository;

    @Spy
    private MeterRegistry meterRegistry = new SimpleMeterRegistry();

    @InjectMocks
    private BookingService bookingService;

    @Test
    void create_whenValid_shouldSaveConfirmedBookingAndDecreaseSeats() {
        TripEntity tripEntity = mock(TripEntity.class);
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(tripEntity));
        when(tripEntity.getStatus()).thenReturn(TripStatus.SCHEDULED);
        when(tripEntity.getAvailableSeats()).thenReturn(5);
        when(tripEntity.getPrice()).thenReturn(new BigDecimal("150000"));

        when(bookingRepository.save(any(BookingEntity.class))).thenAnswer(call -> call.getArgument(0));

        BookingResponse bookingResponse = bookingService.create(USER_ID, new BookingRequest(TRIP_ID, "Nguyen Van A", "0901234567", 2), null);

        ArgumentCaptor<BookingEntity> captor = ArgumentCaptor.forClass(BookingEntity.class);
        var order = inOrder(tripRepository, tripEntity, bookingRepository);
        order.verify(tripRepository).findByIdForUpdate(TRIP_ID);
        order.verify(tripEntity).reserveSeats(2);
        order.verify(tripRepository).flush();
        order.verify(bookingRepository).save(captor.capture());
        BookingEntity newBooking = captor.getValue();
        assertEquals(USER_ID, newBooking.getUserId());
        assertEquals(TRIP_ID, newBooking.getTripId());
        assertEquals(2, newBooking.getQuantity());
        assertEquals(new BigDecimal("150000"), newBooking.getUnitPrice());
        assertEquals(new BigDecimal("300000"), newBooking.getTotalAmount());
        assertEquals(BookingStatus.CONFIRMED, newBooking.getStatus());
        assertNotNull(newBooking.getBookingCode());
        assertTrue(newBooking.getBookingCode().startsWith("BK-"));
        assertEquals(BookingResponse.from(newBooking), bookingResponse);
        assertEquals(1, meterRegistry.get("booking.trip.lock.wait").tag("operation", "create").timer().count());
    }

    @Test
    void create_whenQuantityIsZero_shouldRejectWithoutAccessingDatabase() {
        BusinessException exception = assertThrows(BusinessException.class,
                () -> bookingService.create(USER_ID, new BookingRequest(TRIP_ID, "A", "0901234567", 0), null));

        assertEquals("Quantity must be greater than zero", exception.getMessage());
        verifyNoInteractions(tripRepository, bookingRepository);
    }

    @Test
    void create_whenTripDoesNotExist_shouldThrowNotFound() {
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> bookingService.create(USER_ID, new BookingRequest(TRIP_ID, "A", "0901234567", 1), null));
        verifyNoInteractions(bookingRepository);
    }

    @Test
    void create_whenTripIsNotScheduled_shouldReject() {
        TripEntity tripEntity = mock(TripEntity.class);
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(tripEntity));
        when(tripEntity.getStatus()).thenReturn(TripStatus.CANCELLED);

        assertThrows(BusinessException.class,
                () -> bookingService.create(USER_ID, new BookingRequest(TRIP_ID, "A", "0901234567", 1), null));
        verify(tripEntity, never()).reserveSeats(anyInt());
        verifyNoInteractions(bookingRepository);
    }

    @Test
    void create_whenNotEnoughSeats_shouldReject() {
        TripEntity tripEntity = mock(TripEntity.class);
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(tripEntity));
        when(tripEntity.getStatus()).thenReturn(TripStatus.SCHEDULED);
        when(tripEntity.getAvailableSeats()).thenReturn(1);

        assertThrows(InsufficientSeatsException.class,
                () -> bookingService.create(USER_ID, new BookingRequest(TRIP_ID, "A", "0901234567", 2), null));
        verify(tripEntity, never()).reserveSeats(anyInt());
        verifyNoInteractions(bookingRepository);
    }

    @Test
    void create_whenSeatUpdateFails_shouldRejectWithoutSaving() {
        TripEntity tripEntity = mock(TripEntity.class);
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(tripEntity));
        when(tripEntity.getStatus()).thenReturn(TripStatus.SCHEDULED);
        when(tripEntity.getAvailableSeats()).thenReturn(3);
        doThrow(new DataIntegrityViolationException("Seat write failed")).when(tripRepository).flush();

        assertThrows(DataIntegrityViolationException.class,
                () -> bookingService.create(USER_ID, new BookingRequest(TRIP_ID, "A", "0901234567", 2), null));
        verifyNoInteractions(bookingRepository);
    }

    @Test
    void get_whenOwnerRequestsBooking_shouldReturnBooking() {
        BookingEntity bookingEntity = mock(BookingEntity.class);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(bookingEntity));
        when(bookingEntity.getUserId()).thenReturn(USER_ID);

        assertEquals(BookingResponse.from(bookingEntity), bookingService.get(USER_ID, false, BOOKING_ID));
    }

    @Test
    void get_whenAnotherUserRequestsBooking_shouldThrowForbidden() {
        BookingEntity bookingEntity = mock(BookingEntity.class);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(bookingEntity));
        when(bookingEntity.getUserId()).thenReturn(2L);

        assertThrows(ForbiddenOperationException.class,
                () -> bookingService.get(USER_ID, false, BOOKING_ID));
    }

    @Test
    void get_whenAdminRequestsBooking_shouldReturnBooking() {
        BookingEntity bookingEntity = mock(BookingEntity.class);
        when(bookingRepository.findById(BOOKING_ID)).thenReturn(Optional.of(bookingEntity));

        assertEquals(BookingResponse.from(bookingEntity), bookingService.get(USER_ID, true, BOOKING_ID));
    }

    @Test
    void history_shouldReturnUserBookings() {
        List<BookingEntity> bookings = List.of(mock(BookingEntity.class), mock(BookingEntity.class));
        var pageable = PageRequest.of(0, 20);
        when(bookingRepository.findAllByUserIdOrderByBookedAtDescIdDesc(USER_ID, pageable))
                .thenReturn(new PageImpl<>(bookings));

        when(bookings.get(0).getId()).thenReturn(BOOKING_ID);
        when(bookings.get(1).getId()).thenReturn(BOOKING_ID + 1);
        assertEquals(List.of(BOOKING_ID, BOOKING_ID + 1),
                bookingService.history(USER_ID, pageable).map(BookingHistoryResponse::id).getContent());
        verify(bookingRepository).findAllByUserIdOrderByBookedAtDescIdDesc(USER_ID, pageable);
    }

    @Test
    void cancel_whenOwnerCancelsConfirmedBooking_shouldRestoreSeatsAndUpdateStatus() {
        var bookingEntity = new BookingEntity("BK-100", USER_ID, TRIP_ID, "Passenger", "0901234567", 2,
                BigDecimal.TEN, java.time.LocalDateTime.now(), null);
        var tripEntity = mock(TripEntity.class);
        when(bookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(bookingEntity));
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(tripEntity));
        when(tripEntity.getAvailableSeats()).thenReturn(3);
        var vehicleEntity = mock(VehicleEntity.class);
        when(tripEntity.getVehicle()).thenReturn(vehicleEntity);
        when(vehicleEntity.getSeatCapacity()).thenReturn(10);

        BookingResponse bookingResponse = bookingService.cancel(USER_ID, false, BOOKING_ID);

        assertEquals(BookingStatus.CANCELLED, bookingResponse.status());
        var order = inOrder(bookingRepository, tripRepository, tripEntity);
        order.verify(bookingRepository).findByIdForUpdate(BOOKING_ID);
        order.verify(tripRepository).findByIdForUpdate(TRIP_ID);
        order.verify(tripEntity).restoreSeats(2);
        order.verify(tripRepository).flush();
        assertEquals(BookingStatus.CANCELLED, bookingEntity.getStatus());
        assertEquals(1, meterRegistry.get("booking.trip.lock.wait").tag("operation", "cancel").timer().count());
    }

    @Test
    void cancel_whenNotOwner_shouldThrowForbiddenAndNotRestoreSeats() {
        BookingEntity bookingEntity = mock(BookingEntity.class);
        when(bookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(bookingEntity));
        when(bookingEntity.getUserId()).thenReturn(2L);

        assertThrows(ForbiddenOperationException.class,
                () -> bookingService.cancel(USER_ID, false, BOOKING_ID));
        verifyNoInteractions(tripRepository);
        verify(bookingEntity, never()).cancel();
    }

    @Test
    void cancel_whenAlreadyCancelled_shouldReject() {
        BookingEntity bookingEntity = mock(BookingEntity.class);
        when(bookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(bookingEntity));
        when(bookingEntity.getUserId()).thenReturn(USER_ID);
        when(bookingEntity.getStatus()).thenReturn(BookingStatus.CANCELLED);

        assertThrows(BusinessException.class,
                () -> bookingService.cancel(USER_ID, false, BOOKING_ID));
        verifyNoInteractions(tripRepository);
        verify(bookingEntity, never()).cancel();
    }

    @Test
    void cancel_whenSeatRestoreFails_shouldRejectWithoutUpdatingBooking() {
        BookingEntity bookingEntity = mock(BookingEntity.class);
        TripEntity tripEntity = mock(TripEntity.class);
        when(bookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(bookingEntity));
        when(bookingEntity.getUserId()).thenReturn(USER_ID);
        when(bookingEntity.getStatus()).thenReturn(BookingStatus.CONFIRMED);
        when(bookingEntity.getTripId()).thenReturn(TRIP_ID);
        when(bookingEntity.getQuantity()).thenReturn(2);
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(tripEntity));
        when(tripEntity.getAvailableSeats()).thenReturn(3);
        var vehicleEntity = mock(VehicleEntity.class);
        when(tripEntity.getVehicle()).thenReturn(vehicleEntity);
        when(vehicleEntity.getSeatCapacity()).thenReturn(10);
        doThrow(new DataIntegrityViolationException("Seat write failed")).when(tripRepository).flush();

        assertThrows(DataIntegrityViolationException.class,
                () -> bookingService.cancel(USER_ID, false, BOOKING_ID));
        verify(bookingEntity, never()).cancel();
    }

    @Test
    void cancel_whenRestoringWouldExceedVehicleCapacity_shouldRejectWithoutUpdating() {
        BookingEntity bookingEntity = mock(BookingEntity.class);
        TripEntity tripEntity = mock(TripEntity.class);
        when(bookingRepository.findByIdForUpdate(BOOKING_ID)).thenReturn(Optional.of(bookingEntity));
        when(bookingEntity.getUserId()).thenReturn(USER_ID);
        when(bookingEntity.getStatus()).thenReturn(BookingStatus.CONFIRMED);
        when(bookingEntity.getTripId()).thenReturn(TRIP_ID);
        when(bookingEntity.getQuantity()).thenReturn(2);
        when(tripRepository.findByIdForUpdate(TRIP_ID)).thenReturn(Optional.of(tripEntity));
        when(tripEntity.getAvailableSeats()).thenReturn(9);
        var vehicleEntity = mock(VehicleEntity.class);
        when(tripEntity.getVehicle()).thenReturn(vehicleEntity);
        when(vehicleEntity.getSeatCapacity()).thenReturn(10);

        assertThrows(BusinessException.class,
                () -> bookingService.cancel(USER_ID, false, BOOKING_ID));

        verify(tripEntity, never()).restoreSeats(anyInt());
        verify(bookingEntity, never()).cancel();
    }
}
