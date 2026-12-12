package com.example.busbooking.dto.auth.response;

import com.example.busbooking.dto.user.response.UserResponse;

public record LoginResponse(String token, String tokenType, long expiresIn, UserResponse user) {
    @Override public String toString() { return "LoginResponse[REDACTED]"; }
}
