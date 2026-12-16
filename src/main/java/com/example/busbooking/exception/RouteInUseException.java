package com.example.busbooking.exception;

public class RouteInUseException extends BusinessException {
    public RouteInUseException() {
        super("Route still has scheduled or in-progress trips");
    }
}
