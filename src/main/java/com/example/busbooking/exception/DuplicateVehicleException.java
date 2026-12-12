package com.example.busbooking.exception;

public class DuplicateVehicleException extends BusinessException {
    public DuplicateVehicleException() { super("Vehicle license plate already exists"); }
}
