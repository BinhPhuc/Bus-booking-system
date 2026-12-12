package com.example.busbooking.service;

import com.example.busbooking.cache.TripSearchCache;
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
public class TripService {
    private static final ZoneId TRIP_TIME_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final TripRepository trips;
    private final RouteRepository routes;
    private final VehicleRepository vehicles;
    private final BookingRepository bookings;
    private final TripSearchCache searchCache;
    private final Clock clock;

    public TripService(TripRepository trips, RouteRepository routes, VehicleRepository vehicles,
                       BookingRepository bookings, TripSearchCache searchCache, Clock clock) {
        this.trips = trips;
        this.routes = routes;
        this.vehicles = vehicles;
        this.bookings = bookings;
        this.searchCache = searchCache;
        this.clock = clock;
    }

    public PageResponse<TripResponse> searchTrips(Long originId, Long destinationId,
                                                  LocalDate departureDate, PageRequest page) {
        return searchCache.get(originId, destinationId, departureDate, page, () -> {
            LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), TRIP_TIME_ZONE);
            return PageResponse.from(trips.search(originId, destinationId, startOfDay(departureDate),
                    startOfNextDay(departureDate), now, page).map(TripResponse::from));
        });
    }

    @Transactional(readOnly = true)
    public TripResponse getTripById(Long tripId) {
        return trips.findDetailedById(tripId).map(TripResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found with id: " + tripId));
    }

    @Transactional(readOnly = true)
    public Page<TripResponse> listForAdmin(Long routeId, TripStatus status, LocalDate departureDate,
                                           Pageable pageable) {
        return trips.findForAdmin(routeId, status, startOfDay(departureDate), startOfNextDay(departureDate), pageable)
                .map(TripResponse::from);
    }

    private static LocalDateTime startOfDay(LocalDate date) {
        return date == null ? null : date.atStartOfDay();
    }

    private static LocalDateTime startOfNextDay(LocalDate date) {
        return date == null ? null : date.plusDays(1).atStartOfDay();
    }

    @Transactional
    public TripResponse create(TripRequest request) {
        return saveSchedule(new TripEntity(), request);
    }

    @Transactional
    public TripResponse update(Long tripId, TripRequest request) {
        TripEntity trip = lockedTrip(tripId);
        requireScheduled(trip);
        return saveSchedule(trip, request);
    }

    private TripResponse saveSchedule(TripEntity trip, TripRequest request) {
        validate(request);
        // Lock the route before the vehicle to serialize assignments with catalog changes.
        var route = routes.findByIdForUpdate(request.routeId())
                .orElseThrow(() -> new ResourceNotFoundException("Route not found with id: " + request.routeId()));
        var vehicle = vehicles.findByIdForUpdate(request.vehicleId())
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with id: " + request.vehicleId()));
        if (route.getStatus() != RouteStatus.ACTIVE || vehicle.getStatus() != VehicleStatus.ACTIVE) {
            throw new BusinessException("Route and vehicle must be active");
        }
        int seats = availableSeats(trip, vehicle);
        trip.updateDetails(route, vehicle, request.departureTime(), request.arrivalTime(),
                request.price(), seats, TripStatus.SCHEDULED);
        return TripResponse.from(trips.saveAndFlush(trip));
    }

    private int availableSeats(TripEntity trip, VehicleEntity vehicle) {
        if (trip.getId() == null) return vehicle.getSeatCapacity();
        if (trip.getVehicle().getId().equals(vehicle.getId())) return trip.getAvailableSeats();

        // Booking creation and cancellation take the same trip lock before changing seats.
        long confirmedSeats = bookings.countConfirmedSeats(trip.getId());
        if (confirmedSeats > vehicle.getSeatCapacity()) {
            throw new TripConflictException("Vehicle capacity is smaller than confirmed booked seats");
        }
        return vehicle.getSeatCapacity() - (int) confirmedSeats;
    }

    @Transactional
    public TripResponse cancel(Long tripId) {
        TripEntity trip = lockedTrip(tripId);
        if (trip.getStatus() == TripStatus.CANCELLED) return TripResponse.from(trip);
        requireScheduled(trip);
        if (bookings.countConfirmedSeats(tripId) > 0) {
            throw new TripConflictException("Trip has confirmed bookings and cannot be cancelled");
        }
        trip.cancel();
        return TripResponse.from(trips.saveAndFlush(trip));
    }

    private TripEntity lockedTrip(Long tripId) {
        return trips.findByIdForUpdate(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found with id: " + tripId));
    }

    private void requireScheduled(TripEntity trip) {
        if (trip.getStatus() != TripStatus.SCHEDULED) {
            throw new TripConflictException("Only scheduled trips can be changed or cancelled");
        }
    }

    private void validate(TripRequest request) {
        if (request == null || request.routeId() == null || request.routeId() <= 0
                || request.vehicleId() == null || request.vehicleId() <= 0
                || request.departureTime() == null || request.arrivalTime() == null
                || !request.arrivalTime().isAfter(request.departureTime())
                || request.price() == null || request.price().signum() < 0
                || request.price().scale() > 2
                || request.price().compareTo(new java.math.BigDecimal("9999999999.99")) > 0) {
            throw new BusinessException("Invalid trip times, price or references");
        }
    }
}
