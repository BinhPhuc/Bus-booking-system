package com.example.busbooking.exception;

import lombok.Getter;

@Getter
public class InvalidOperatorInputException extends BusinessException {
    private final String field;

    public InvalidOperatorInputException(String field, String message) {
        super(message);
        this.field = field;
    }
}
