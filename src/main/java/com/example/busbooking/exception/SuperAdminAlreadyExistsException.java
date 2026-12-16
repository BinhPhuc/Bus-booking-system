package com.example.busbooking.exception;

public class SuperAdminAlreadyExistsException extends BusinessException {
    public SuperAdminAlreadyExistsException() { super("A super admin already exists"); }
}
