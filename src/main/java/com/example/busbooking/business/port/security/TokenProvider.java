package com.example.busbooking.business.port.security;

import com.example.busbooking.security.IssuedToken;

public interface TokenProvider {
    IssuedToken issue(Long userId);
}
