package com.example.busbooking.entity;

import com.example.busbooking.enums.TripStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.OptimisticLockType;
import org.hibernate.annotations.OptimisticLocking;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "trips")
@DynamicUpdate
// Include the previous seat count in the UPDATE if this trip was read before taking the lock.
@OptimisticLocking(type = OptimisticLockType.DIRTY)
public class TripEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "route_id", nullable = false)
    private RouteEntity route;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "vehicle_id", nullable = false)
    private VehicleEntity vehicle;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "departure_time", nullable = false)
    private LocalDateTime departureTime;

    @Column(name = "arrival_time", nullable = false)
    private LocalDateTime arrivalTime;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal price;

    @Column(name = "available_seats", nullable = false)
    private int availableSeats;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TripStatus status;

    public void updateDetails(RouteEntity route, VehicleEntity vehicle, LocalDateTime departureTime,
                              LocalDateTime arrivalTime, BigDecimal price, int availableSeats, TripStatus status) {
        this.route = route;
        this.vehicle = vehicle;
        this.departureTime = departureTime;
        this.arrivalTime = arrivalTime;
        this.price = price;
        this.availableSeats = availableSeats;
        this.status = status;
    }

    public void reserveSeats(int quantity) { availableSeats -= quantity; }
    public void restoreSeats(int quantity) { availableSeats += quantity; }
    public void cancel() { status = TripStatus.CANCELLED; }

    public Long getId() { return id; }
    public LocalDateTime getDepartureTime() { return departureTime; }
    public LocalDateTime getArrivalTime() { return arrivalTime; }
    public BigDecimal getPrice() { return price; }
    public int getAvailableSeats() { return availableSeats; }
    public TripStatus getStatus() { return status; }
    public RouteEntity getRoute() { return route; }
    public VehicleEntity getVehicle() { return vehicle; }
    public LocalDateTime getCreatedAt() { return createdAt; }
}
