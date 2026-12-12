package com.example.busbooking.business.port.repository;

import com.example.busbooking.domain.model.Trip;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import java.time.LocalDate;
import java.util.Optional;

public interface TripRepository {
    Page<Trip> findForAdmin(Long routeId, com.example.busbooking.enums.TripStatus status, LocalDate departureDate, Pageable pageable);

    Trip save(Trip trip);

    Page<Trip> search(
            Long originId,
            Long destinationId,
            LocalDate departureDate,
            Pageable pageable);

    Optional<Trip> findById(Long tripId);

    Optional<Trip> findByIdForUpdate(Long tripId);

    boolean updateAvailableSeats(Long tripId, int seatDelta);
}
