package com.example.busbooking.exception;

public class OperatorInUseException extends BusinessException {
    public OperatorInUseException() {
        super("Operator still has operational vehicles or trips");
    }
}
