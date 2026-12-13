package com.example.busbooking.security;

import com.example.busbooking.cache.PrincipalCache;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.JwtAuthenticationException;
import com.example.busbooking.repository.UserRepository;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public final class CurrentUserLoader {
    private final UserRepository users;
    private final PrincipalCache cache;

    public AuthenticatedPrincipal loadById(Long userId) {
        if (userId == null || userId <= 0) { throw new JwtAuthenticationException(); }
        return cache.get(userId, () -> loadFromDatabase(userId));
    }

    private AuthenticatedPrincipal loadFromDatabase(Long userId) {
        var user = users.findById(userId).orElseThrow(JwtAuthenticationException::new);
        if (user.getStatus() != UserStatus.ACTIVE || !user.isEmailVerified()
                || user.getRole() == null || user.getRole().getName() == null) {
            throw new JwtAuthenticationException();
        }
        return new AuthenticatedPrincipal(user.getId(), user.getEmail(), user.getRole().getName());
    }
}
