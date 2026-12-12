package com.example.busbooking.exception;

public class RouteEndpointsLockedException extends BusinessException {
    public RouteEndpointsLockedException() {
        super("Route endpoints cannot be changed after the route has trips");
    }
}
