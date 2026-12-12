package com.example.busbooking.service;

import com.example.busbooking.business.port.repository.BookingRepository;
import com.example.busbooking.business.port.repository.TripRepository;
import com.example.busbooking.domain.model.Trip;
import com.example.busbooking.dto.trip.request.TripRequest;
import com.example.busbooking.entity.VehicleEntity;
import com.example.busbooking.enums.RouteStatus;
import com.example.busbooking.enums.TripStatus;
import com.example.busbooking.enums.VehicleStatus;
import com.example.busbooking.exception.BusinessException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.exception.TripConflictException;
import com.example.busbooking.repository.RouteRepository;
import com.example.busbooking.repository.VehicleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;

@Service
public class TripService {

    private final TripRepository tripRepository;
    private final RouteRepository routeRepository;
    private final VehicleRepository vehicleRepository;
    private final BookingRepository bookingRepository;

    public TripService(TripRepository tripRepository, RouteRepository routeRepository,
                       VehicleRepository vehicleRepository, BookingRepository bookingRepository) {
        this.tripRepository = tripRepository;
        this.routeRepository = routeRepository;
        this.vehicleRepository = vehicleRepository;
        this.bookingRepository = bookingRepository;
    }

    @Transactional(readOnly = true)
    public Page<Trip> listForAdmin(Long routeId, TripStatus status, LocalDate departureDate, Pageable pageable) {
        return tripRepository.findForAdmin(routeId, status, departureDate, pageable);
    }

    @Transactional
    public Trip create(TripRequest request) {
        VehicleEntity vehicle = validate(request);
        return tripRepository.save(new Trip(null, request.routeId(), request.vehicleId(),
                request.departureTime(), request.arrivalTime(), request.price(),
                vehicle.getSeatCapacity(), TripStatus.SCHEDULED));
    }

    @Transactional
    public Trip update(Long tripId, TripRequest request) {
        Trip current = lockedTrip(tripId);
        requireScheduled(current);
        VehicleEntity vehicle = validate(request);
        int availableSeats = current.getAvailableSeats();
        if (!current.getVehicleId().equals(request.vehicleId())) {
            // Booking creation/cancellation takes this same trip lock before changing seats/status.
            long confirmedSeats = bookingRepository.countConfirmedSeats(tripId);
            if (confirmedSeats > vehicle.getSeatCapacity()) {
                throw new TripConflictException("Vehicle capacity is smaller than confirmed booked seats");
            }
            availableSeats = vehicle.getSeatCapacity() - (int) confirmedSeats;
        }
        return tripRepository.save(new Trip(tripId, request.routeId(), request.vehicleId(),
                request.departureTime(), request.arrivalTime(), request.price(), availableSeats, current.getStatus()));
    }

    private Trip lockedTrip(Long tripId) {
        return tripRepository.findByIdForUpdate(tripId)
                .orElseThrow(() -> new ResourceNotFoundException("Trip not found with id: " + tripId));
    }

    @Transactional
    public Trip cancel(Long tripId) {
        Trip current = lockedTrip(tripId);
        if (current.getStatus() == TripStatus.CANCELLED) return current;
        requireScheduled(current);
        // Phase 1 policy: refunds and mass booking cancellation require business approval.
        if (bookingRepository.countConfirmedSeats(tripId) > 0) {
            throw new TripConflictException("Trip has confirmed bookings and cannot be cancelled");
        }
        return tripRepository.save(new Trip(tripId, current.getRouteId(), current.getVehicleId(),
                current.getDepartureTime(), current.getArrivalTime(), current.getPrice(),
                current.getAvailableSeats(), TripStatus.CANCELLED));
    }

    private void requireScheduled(Trip trip) {
        if (trip.getStatus() != TripStatus.SCHEDULED) {
            throw new TripConflictException("Only scheduled trips can be changed or cancelled");
        }
    }

    private VehicleEntity validate(TripRequest request) {
        if (request == null || request.routeId() == null || request.routeId() <= 0
                || request.vehicleId() == null || request.vehicleId() <= 0
                || request.departureTime() == null || request.arrivalTime() == null
                || !request.arrivalTime().isAfter(request.departureTime())
                || request.price() == null || request.price().signum() < 0
                || request.price().scale() > 2
                || request.price().compareTo(new java.math.BigDecimal("9999999999.99")) > 0) {
            throw new BusinessException("Invalid trip times, price or references");
        }
        // Serialize trip assignment with route endpoint/status changes.
        var route = routeRepository.findByIdForUpdate(request.routeId())
                .orElseThrow(() -> new ResourceNotFoundException("Route not found with id: " + request.routeId()));
        // Serialize trip assignment with vehicle capacity/status/identity changes.
        VehicleEntity vehicle = vehicleRepository.findByIdForUpdate(request.vehicleId())
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found with id: " + request.vehicleId()));
        if (route.getStatus() != RouteStatus.ACTIVE || vehicle.getStatus() != VehicleStatus.ACTIVE) {
            throw new BusinessException("Route and vehicle must be active");
        }
        return vehicle;
    }

    public Page<Trip> searchTrips(
            Long originId,
            Long destinationId,
            LocalDate departureDate,
            Pageable pageable) {

        return tripRepository.search(
                originId,
                destinationId,
                departureDate,
                pageable
        );
    }

    public Trip getTripById(Long tripId) {
        return tripRepository.findById(tripId)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Trip not found with id: " + tripId
                        )
                );
    }
}
