package com.example.busbooking.exception;

public class TripConflictException extends RuntimeException {
    public TripConflictException(String message) {
        super(message);
    }
}
