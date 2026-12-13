package com.example.busbooking.service;

import com.example.busbooking.dto.common.PageResponse;
import com.example.busbooking.dto.trip.request.TripRequest;
import com.example.busbooking.dto.trip.response.TripResponse;
import com.example.busbooking.entity.TripEntity;
import com.example.busbooking.entity.VehicleEntity;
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
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

@Service
@RequiredArgsConstructor
public class TripService {
    private static final ZoneId TRIP_TIME_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final VehicleRepository vehicleRepository;
    private final BookingRepository bookingRepository;
    private final Clock clock;

    @Cacheable(cacheNames = "tripSearch",
            key = "#originId + ':' + #destinationId + ':' + #departureDate + ':' + "
                    + "#page.pageNumber + ':' + #page.pageSize",
            unless = "@cachePolicy.hasImminentDeparture(#result)")
    public PageResponse<TripResponse> searchTrips(Long originId, Long destinationId,
                                                  LocalDate departureDate, PageRequest page) {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), TRIP_TIME_ZONE);
        return PageResponse.from(tripRepository.search(originId, destinationId, startOfDay(departureDate),
                startOfNextDay(departureDate), now, page).map(TripResponse::from));
    }

    @Transactional(readOnly = true)
    public TripResponse getTripById(Long tripId) {
        return tripRepository.findDetailedById(tripId).map(TripResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found with id: " + tripId));
    }

    @Transactional(readOnly = true)
    public Page<TripResponse> listForAdmin(Long routeId, TripStatus status, LocalDate departureDate,
                                           Pageable pageable) {
        return tripRepository.findForAdmin(routeId, status, startOfDay(departureDate),
                        startOfNextDay(departureDate), pageable)
                .map(TripResponse::from);
    }

    private static LocalDateTime startOfDay(LocalDate date) {
        return date == null ? null : date.atStartOfDay();
    }

    private static LocalDateTime startOfNextDay(LocalDate date) {
        return date == null ? null : date.plusDays(1).atStartOfDay();
    }

    @Transactional
    public TripResponse create(TripRequest tripRequest) {
        return saveSchedule(new TripEntity(), tripRequest);
    }

    @Transactional
    public TripResponse update(Long tripId, TripRequest tripRequest) {
        TripEntity tripEntity = lockedTrip(tripId);
        requireScheduled(tripEntity);
        return saveSchedule(tripEntity, tripRequest);
    }

    private TripResponse saveSchedule(TripEntity tripEntity, TripRequest tripRequest) {
        validate(tripRequest);
        // Lock the route before the vehicle to serialize assignments with catalog changes.
        var routeEntity = routeRepository.findByIdForUpdate(tripRequest.routeId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Route not found with id: " + tripRequest.routeId()));
        var vehicleEntity = vehicleRepository.findByIdForUpdate(tripRequest.vehicleId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Vehicle not found with id: " + tripRequest.vehicleId()));
        if (routeEntity.getStatus() != RouteStatus.ACTIVE || vehicleEntity.getStatus() != VehicleStatus.ACTIVE) {
            throw new BusinessException("Route and vehicle must be active");
        }
        int seats = availableSeats(tripEntity, vehicleEntity);
        tripEntity.updateDetails(routeEntity, vehicleEntity, tripRequest.departureTime(), tripRequest.arrivalTime(),
                tripRequest.price(), seats, TripStatus.SCHEDULED);
        return TripResponse.from(tripRepository.saveAndFlush(tripEntity));
    }

    private int availableSeats(TripEntity tripEntity, VehicleEntity vehicleEntity) {
        if (tripEntity.getId() == null) return vehicleEntity.getSeatCapacity();
        if (tripEntity.getVehicle().getId().equals(vehicleEntity.getId())) return tripEntity.getAvailableSeats();

        // Booking creation and cancellation take the same trip lock before changing seats.
        long confirmedSeats = bookingRepository.countConfirmedSeats(tripEntity.getId());
        if (confirmedSeats > vehicleEntity.getSeatCapacity()) {
            throw new TripConflictException("Vehicle capacity is smaller than confirmed booked seats");
        }
        return vehicleEntity.getSeatCapacity() - (int) confirmedSeats;
    }

    @Transactional
    public TripResponse cancel(Long tripId) {
        TripEntity tripEntity = lockedTrip(tripId);
        if (tripEntity.getStatus() == TripStatus.CANCELLED) return TripResponse.from(tripEntity);
        requireScheduled(tripEntity);
        if (bookingRepository.countConfirmedSeats(tripId) > 0) {
            throw new TripConflictException("Trip has confirmed bookings and cannot be cancelled");
        }
        tripEntity.cancel();
        return TripResponse.from(tripRepository.saveAndFlush(tripEntity));
    }

    private TripEntity lockedTrip(Long tripId) {
        return tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found with id: " + tripId));
    }

    private void requireScheduled(TripEntity tripEntity) {
        if (tripEntity.getStatus() != TripStatus.SCHEDULED) {
            throw new TripConflictException("Only scheduled trips can be changed or cancelled");
        }
    }

    private void validate(TripRequest tripRequest) {
        if (tripRequest == null || tripRequest.routeId() == null || tripRequest.routeId() <= 0
                || tripRequest.vehicleId() == null || tripRequest.vehicleId() <= 0
                || tripRequest.departureTime() == null || tripRequest.arrivalTime() == null
                || !tripRequest.arrivalTime().isAfter(tripRequest.departureTime())
                || tripRequest.price() == null || tripRequest.price().signum() < 0
                || tripRequest.price().scale() > 2
                || tripRequest.price().compareTo(new java.math.BigDecimal("9999999999.99")) > 0) {
            throw new BusinessException("Invalid trip times, price or references");
        }
    }
}
