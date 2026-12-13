package com.example.busbooking.security;

import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.JwtAuthenticationException;
import com.example.busbooking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;

@RequiredArgsConstructor
public class CurrentUserLoader {
    private final UserRepository users;

    @Cacheable(cacheNames = "principals", cacheManager = "principalRedisCacheManager",
            key = "#userId", condition = "#userId != null && #userId > 0", sync = true)
    public AuthenticatedPrincipal loadById(Long userId) {
        if (userId == null || userId <= 0) { throw new JwtAuthenticationException(); }
        var user = users.findById(userId).orElseThrow(JwtAuthenticationException::new);
        if (user.getStatus() != UserStatus.ACTIVE || !user.isEmailVerified()
                || user.getRole() == null || user.getRole().getName() == null) {
            throw new JwtAuthenticationException();
        }
        return new AuthenticatedPrincipal(user.getId(), user.getEmail(), user.getRole().getName());
    }
}
