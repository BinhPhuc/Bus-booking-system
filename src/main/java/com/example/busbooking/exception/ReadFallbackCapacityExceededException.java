package com.example.busbooking.exception;

import org.springframework.dao.DataAccessResourceFailureException;

public final class ReadFallbackCapacityExceededException extends DataAccessResourceFailureException {
    public ReadFallbackCapacityExceededException() {
        super("Too many concurrent database fallback reads");
    }
}
