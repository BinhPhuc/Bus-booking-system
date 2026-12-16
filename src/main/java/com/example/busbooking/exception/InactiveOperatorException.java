package com.example.busbooking.exception;

public class InactiveOperatorException extends BusinessException {
    public InactiveOperatorException() { super("Operator must be active for this vehicle state"); }
}
