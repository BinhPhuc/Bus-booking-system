package com.example.busbooking.exception;

public class LocationInUseException extends BusinessException {
    public LocationInUseException() {
        super("Location is referenced by a route");
    }
}
