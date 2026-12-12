package com.example.busbooking.exception;

public class VehicleInUseException extends BusinessException {
    public VehicleInUseException() { super("Vehicle still has scheduled or in-progress trips"); }
}
