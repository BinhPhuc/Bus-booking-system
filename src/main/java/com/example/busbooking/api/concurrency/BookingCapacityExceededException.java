package com.example.busbooking.api.concurrency;

public class BookingCapacityExceededException extends RuntimeException {
    public BookingCapacityExceededException() {
        super("Too many bookings are being processed");
    }
}
