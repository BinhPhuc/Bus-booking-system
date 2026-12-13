package com.example.busbooking.exception;

public class IdempotencyKeyConflictException extends BusinessException {
    public IdempotencyKeyConflictException() {
        super("Idempotency-Key was already used for a different booking request");
    }
}
