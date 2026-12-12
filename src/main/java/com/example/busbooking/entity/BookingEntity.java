package com.example.busbooking.entity;

import com.example.busbooking.enums.BookingStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@DynamicUpdate
@Table(name = "bookings", uniqueConstraints = @UniqueConstraint(name = "uk_bookings_code", columnNames = "booking_code"))
public class BookingEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "booking_code", nullable = false, updatable = false)
    private String bookingCode;
    @Column(name = "user_id", nullable = false)
    private Long userId;
    @Column(name = "trip_id", nullable = false)
    private Long tripId;
    @Column(name = "passenger_name", nullable = false)
    private String passengerName;
    @Column(name = "passenger_phone", nullable = false)
    private String passengerPhone;
    @Column(nullable = false)
    private int quantity;
    @Column(name = "unit_price", nullable = false, precision = 12, scale = 2)
    private BigDecimal unitPrice;
    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BookingStatus status;
    @Column(name = "booked_at", nullable = false)
    private LocalDateTime bookedAt;

    protected BookingEntity() {}

    public BookingEntity(String bookingCode, Long userId, Long tripId, String passengerName,
                         String passengerPhone, int quantity, BigDecimal unitPrice, LocalDateTime bookedAt) {
        this.bookingCode = bookingCode;
        this.userId = userId;
        this.tripId = tripId;
        this.passengerName = passengerName;
        this.passengerPhone = passengerPhone;
        this.quantity = quantity;
        this.unitPrice = unitPrice;
        this.totalAmount = unitPrice.multiply(BigDecimal.valueOf(quantity));
        this.status = BookingStatus.CONFIRMED;
        this.bookedAt = bookedAt;
    }

    public Long getId() { return id; }
    public String getBookingCode() { return bookingCode; }
    public Long getUserId() { return userId; }
    public Long getTripId() { return tripId; }
    public String getPassengerName() { return passengerName; }
    public String getPassengerPhone() { return passengerPhone; }
    public int getQuantity() { return quantity; }
    public BigDecimal getUnitPrice() { return unitPrice; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public BookingStatus getStatus() { return status; }
    public LocalDateTime getBookedAt() { return bookedAt; }

    public void cancel() { status = BookingStatus.CANCELLED; }
    public void setPassengerName(String passengerName) { this.passengerName = passengerName; }
    public void setPassengerPhone(String passengerPhone) { this.passengerPhone = passengerPhone; }
}
