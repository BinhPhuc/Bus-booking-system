package com.example.busbooking.exception;

public class DuplicateEmailException extends BusinessException {
    public DuplicateEmailException() {
        super("Email is already registered");
    }
}
