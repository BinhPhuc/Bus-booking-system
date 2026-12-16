package com.example.busbooking.exception;

public class InsufficientSeatsException extends BusinessException {
    public InsufficientSeatsException(String message) {
        super(message);
    }
}
