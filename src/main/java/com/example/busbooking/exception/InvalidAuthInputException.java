package com.example.busbooking.exception;

import lombok.Getter;

@Getter
public class InvalidAuthInputException extends BusinessException {
    private final String field;

    public InvalidAuthInputException(String field, String message) {
        super(message);
        this.field = field;
    }
}
