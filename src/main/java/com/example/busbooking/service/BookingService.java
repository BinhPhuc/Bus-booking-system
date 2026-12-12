package com.example.busbooking.service;

import com.example.busbooking.dto.booking.request.BookingRequest;
import com.example.busbooking.dto.booking.response.BookingHistoryResponse;
import com.example.busbooking.dto.booking.response.BookingResponse;
import com.example.busbooking.entity.BookingEntity;
import com.example.busbooking.entity.TripEntity;
import com.example.busbooking.enums.BookingStatus;
import com.example.busbooking.enums.TripStatus;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.ForbiddenOperationException;
import com.example.busbooking.exception.InsufficientSeatsException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.repository.BookingRepository;
import com.example.busbooking.repository.TripRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class BookingService {
    private final BookingRepository bookingRepository;
    private final TripRepository tripRepository;
    // Time spent waiting for (and taking) the trip row lock, per operation.
    private final Timer createLockWait;
    private final Timer cancelLockWait;

    public BookingService(BookingRepository bookingRepository, TripRepository tripRepository,
                          MeterRegistry meterRegistry) {
        this.bookingRepository = bookingRepository;
        this.tripRepository = tripRepository;
        this.createLockWait = lockWaitTimer(meterRegistry, "create");
        this.cancelLockWait = lockWaitTimer(meterRegistry, "cancel");
    }

    private static Timer lockWaitTimer(MeterRegistry meterRegistry, String operation) {
        return Timer.builder("booking.trip.lock.wait")
                .description("Time to acquire the trip row lock")
                .tag("operation", operation)
                .register(meterRegistry);
    }

    @Transactional
    public BookingResponse create(Long userId, BookingRequest request) {
        Long tripId = request.tripId();
        int quantity = request.quantity();
        if (quantity <= 0) throw new BusinessException("Quantity must be greater than zero");
        TripEntity trip = createLockWait.record(() -> tripRepository.findByIdForUpdate(tripId))
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found with id: " + tripId));
        if (trip.getStatus() != TripStatus.SCHEDULED) {
            throw new BusinessException("Trip is not available for booking");
        }
        if (trip.getAvailableSeats() < quantity) {
            throw new InsufficientSeatsException("Not enough available seats");
        }
        // Flush the locked trip first. A failed booking insert rolls back this change too.
        trip.reserveSeats(quantity);
        tripRepository.flush();
        String code = "BK-" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        var booking = new BookingEntity(code, userId, tripId, request.passengerName(),
                request.passengerPhone(), quantity, trip.getPrice(), LocalDateTime.now());
        return BookingResponse.from(bookingRepository.save(booking));
    }

    @Transactional(readOnly = true)
    public BookingResponse get(Long userId, boolean admin, Long bookingId) {
        BookingEntity booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));
        verifyAccess(userId, admin, booking);
        return BookingResponse.from(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingHistoryResponse> history(Long userId) {
        return bookingRepository.findAllByUserIdOrderByBookedAtDesc(userId).stream()
                .map(BookingHistoryResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public Page<BookingResponse> listForAdmin(Long userId, Long tripId, BookingStatus status, Pageable pageable) {
        return bookingRepository.findForAdmin(userId, tripId, status, pageable).map(BookingResponse::from);
    }

    @Transactional
    public BookingResponse cancel(Long userId, boolean admin, Long bookingId) {
        BookingEntity booking = bookingRepository.findByIdForUpdate(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found with id: " + bookingId));
        verifyAccess(userId, admin, booking);
        if (booking.getStatus() == BookingStatus.CANCELLED) {
            throw new BusinessException("Booking is already cancelled");
        }
        TripEntity trip = cancelLockWait.record(() -> tripRepository.findByIdForUpdate(booking.getTripId()))
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Trip not found with id: " + booking.getTripId()));
        if (trip.getVehicle() == null
                || (long) trip.getAvailableSeats() + booking.getQuantity() > trip.getVehicle().getSeatCapacity()) {
            throw new BusinessException("Unable to restore available seats");
        }
        trip.restoreSeats(booking.getQuantity());
        tripRepository.flush();
        booking.cancel();
        return BookingResponse.from(booking);
    }

    private void verifyAccess(Long userId, boolean admin, BookingEntity booking) {
        if (!admin && !booking.getUserId().equals(userId)) {
            throw new ForbiddenOperationException("You do not have access to this booking");
        }
    }
}
