package com.example.busbooking.exception;

public class BookingCapacityExceededException extends RuntimeException {
    public BookingCapacityExceededException() {
        super("Too many bookings are being processed");
    }
}
