package com.example.busbooking.entity;

import com.example.busbooking.enums.VehicleStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;
import java.time.LocalDateTime;

@Entity
@Table(name = "vehicles")
public class VehicleEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "operator_id", nullable = false)
    private OperatorEntity operator;

    @Column(name = "license_plate", nullable = false, length = 20)
    private String licensePlate;

    @Column(name = "vehicle_type", nullable = false, length = 50)
    private String vehicleType;
    @Column(name = "seat_capacity", nullable = false)
    private int seatCapacity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private VehicleStatus status;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected VehicleEntity() {}

    public VehicleEntity(OperatorEntity operator, String licensePlate, String vehicleType,
                         int seatCapacity, VehicleStatus status) {
        updateDetails(operator, licensePlate, vehicleType, seatCapacity, status);
    }

    public Long getId() { return id; }
    public String getLicensePlate() { return licensePlate; }
    public VehicleStatus getStatus() { return status; }
    public String getVehicleType() { return vehicleType; }
    public int getSeatCapacity() { return seatCapacity; }
    public OperatorEntity getOperator() { return operator; }
    public LocalDateTime getCreatedAt() { return createdAt; }

    public void updateDetails(OperatorEntity operator, String licensePlate, String vehicleType,
                              int seatCapacity, VehicleStatus status) {
        this.operator = operator;
        this.licensePlate = licensePlate;
        this.vehicleType = vehicleType;
        this.seatCapacity = seatCapacity;
        this.status = status;
    }
}
