package com.example.busbooking.exception;

public class ResourceNotFoundException extends BusinessException {
    public ResourceNotFoundException() { super("User not found"); }
    public ResourceNotFoundException(String message) { super(message); }
}
