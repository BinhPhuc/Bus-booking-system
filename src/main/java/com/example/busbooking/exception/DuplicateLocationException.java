package com.example.busbooking.exception;

public class DuplicateLocationException extends BusinessException {
    public DuplicateLocationException() {
        super("Location already exists");
    }
}
