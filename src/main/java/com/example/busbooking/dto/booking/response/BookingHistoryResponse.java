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
    public static BookingHistoryResponse from(BookingEntity booking) {
        return new BookingHistoryResponse(booking.getId(), booking.getBookingCode(), booking.getTripId(),
                booking.getPassengerName(), booking.getPassengerPhone(), booking.getQuantity(),
                booking.getTotalAmount(), booking.getStatus(), booking.getBookedAt());
    }
}
