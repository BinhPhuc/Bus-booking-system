package com.example.busbooking.security;

import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.JwtAuthenticationException;
import com.example.busbooking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;

@RequiredArgsConstructor
public class CurrentUserLoader {
    private final UserRepository userRepository;

    @Cacheable(cacheNames = "principals", cacheManager = "principalRedisCacheManager",
            key = "#userId", condition = "#userId != null && #userId > 0", sync = true)
    public AuthenticatedPrincipal loadById(Long userId) {
        if (userId == null || userId <= 0) { throw new JwtAuthenticationException(); }
        var userEntity = userRepository.findById(userId).orElseThrow(JwtAuthenticationException::new);
        if (userEntity.getStatus() != UserStatus.ACTIVE || !userEntity.isEmailVerified()
                || userEntity.getRole() == null || userEntity.getRole().getName() == null) {
            throw new JwtAuthenticationException();
        }
        return new AuthenticatedPrincipal(userEntity.getId(), userEntity.getEmail(), userEntity.getRole().getName());
    }
}
