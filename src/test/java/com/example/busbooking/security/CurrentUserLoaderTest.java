package com.example.busbooking.security;

import com.example.busbooking.cache.PrincipalCache;
import com.example.busbooking.entity.RoleEntity;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.JwtAuthenticationException;
import com.example.busbooking.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import java.time.Duration;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CurrentUserLoaderTest {
    private final UserRepository users = mock(UserRepository.class);
    private final CurrentUserLoader loader = new CurrentUserLoader(users, PrincipalCache.disabled());

    @Test
    void loadsOnlySafeIdentityAndReadsUpdatedRoleEachTimeWhenCacheIsDisabled() {
        when(users.findById(42L)).thenReturn(Optional.of(user(UserStatus.ACTIVE, true, RoleName.USER)))
                .thenReturn(Optional.of(user(UserStatus.ACTIVE, true, RoleName.ADMIN)));
        var first = loader.loadById(42L);
        assertThat(first.getName()).isEqualTo("42");
        assertThat(first.email()).isEqualTo("hoang@example.com");
        assertThat(first.role()).isEqualTo(RoleName.USER);
        assertThat(first.toString()).doesNotContain("hash-fixture");
        assertThat(loader.loadById(42L).role()).isEqualTo(RoleName.ADMIN);
        verify(users, times(2)).findById(42L);
    }

    @Test
    void redisOutageFallsBackToTheSameDatabaseEligibilityChecks() {
        var redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenThrow(new RedisConnectionFailureException("offline"));
        var cachedLoader = new CurrentUserLoader(users, new PrincipalCache(redis, Duration.ofSeconds(60)));
        when(users.findById(42L)).thenReturn(Optional.of(user(UserStatus.ACTIVE, true, RoleName.USER)))
                .thenReturn(Optional.of(user(UserStatus.INACTIVE, true, RoleName.USER)));

        assertThat(cachedLoader.loadById(42L).role()).isEqualTo(RoleName.USER);
        assertThatThrownBy(() -> cachedLoader.loadById(42L)).isInstanceOf(JwtAuthenticationException.class);
    }

    @Test
    void deniesDeletedInactiveUnverifiedOrMissingRoleAccounts() {
        when(users.findById(42L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> loader.loadById(42L)).isInstanceOf(JwtAuthenticationException.class);
        for (UserEntity invalid : new UserEntity[] {user(UserStatus.INACTIVE, true, RoleName.USER),
                user(UserStatus.ACTIVE, false, RoleName.USER), user(UserStatus.ACTIVE, true, null)}) {
            when(users.findById(42L)).thenReturn(Optional.of(invalid));
            assertThatThrownBy(() -> loader.loadById(42L)).isInstanceOf(JwtAuthenticationException.class)
                    .hasMessage("Authentication is required");
        }
    }

    @Test
    void deniesInvalidIdsBeforeAccessingRepository() {
        for (Long id : new Long[] {null, 0L, -1L}) {
            assertThatThrownBy(() -> loader.loadById(id)).isInstanceOf(JwtAuthenticationException.class);
        }
        verifyNoInteractions(users);
    }

    @Test
    void databaseOutageIsNotDisguisedAsInvalidAuthentication() {
        when(users.findById(42L)).thenThrow(new IllegalStateException("database unavailable"));
        assertThatThrownBy(() -> loader.loadById(42L)).isInstanceOf(IllegalStateException.class)
                .hasMessage("database unavailable");
    }

    private UserEntity user(UserStatus status, boolean verified, RoleName role) {
        return new UserEntity(42L, "Hoang", "hoang@example.com", "hash-fixture", "0901234567",
                role == null ? null : new RoleEntity(1L, role), status, verified);
    }
}
