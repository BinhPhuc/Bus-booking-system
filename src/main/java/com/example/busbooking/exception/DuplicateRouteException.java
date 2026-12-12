package com.example.busbooking.exception;

public class DuplicateRouteException extends BusinessException {
    public DuplicateRouteException() {
        super("Route already exists");
    }
}
