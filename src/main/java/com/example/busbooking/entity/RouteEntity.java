package com.example.busbooking.entity;

import com.example.busbooking.enums.RouteStatus;
import jakarta.persistence.*;

@Entity
@Table(name = "routes")
public class RouteEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "origin_id", nullable = false)
    private LocationEntity origin;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destination_id", nullable = false)
    private LocationEntity destination;

    @Column(name = "estimated_duration_minutes", nullable = false)
    private int estimatedDurationMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RouteStatus status;

    protected RouteEntity() {}

    public RouteEntity(LocationEntity origin, LocationEntity destination, int estimatedDurationMinutes, RouteStatus status) {
        updateDetails(origin, destination, estimatedDurationMinutes, status);
    }

    public Long getId() { return id; }
    public RouteStatus getStatus() { return status; }
    public LocationEntity getOrigin() { return origin; }
    public LocationEntity getDestination() { return destination; }
    public int getEstimatedDurationMinutes() { return estimatedDurationMinutes; }

    public void updateDetails(LocationEntity origin, LocationEntity destination, int estimatedDurationMinutes, RouteStatus status) {
        this.origin = origin;
        this.destination = destination;
        this.estimatedDurationMinutes = estimatedDurationMinutes;
        this.status = status;
    }
}
