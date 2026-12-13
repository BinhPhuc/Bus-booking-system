package com.example.busbooking.dto.booking.response;

import com.example.busbooking.entity.BookingEntity;
import com.example.busbooking.enums.BookingStatus;
import java.math.BigDecimal;
import java.time.LocalDateTime;

public record BookingHistoryResponse(
        Long id,
        String bookingCode,
        Long tripId,
        String passengerName,
        String passengerPhone,
        int quantity,
        BigDecimal totalAmount,
        BookingStatus status,
        LocalDateTime bookedAt
) {
    public static BookingHistoryResponse from(BookingEntity bookingEntity) {
        return new BookingHistoryResponse(bookingEntity.getId(), bookingEntity.getBookingCode(),
                bookingEntity.getTripId(), bookingEntity.getPassengerName(), bookingEntity.getPassengerPhone(),
                bookingEntity.getQuantity(), bookingEntity.getTotalAmount(), bookingEntity.getStatus(), bookingEntity.getBookedAt());
    }
}
