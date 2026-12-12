package com.example.busbooking.exception;

public class InvalidVerificationCodeException extends BusinessException {
    public InvalidVerificationCodeException() { super("Verification code is invalid or expired"); }
}
