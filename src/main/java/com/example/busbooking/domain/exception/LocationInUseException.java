package com.example.busbooking.domain.exception;

public class LocationInUseException extends BusinessException {
    public LocationInUseException() {
        super("Location is referenced by a route");
    }
}
