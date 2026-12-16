package com.example.busbooking.security;

import com.example.busbooking.entity.RoleEntity;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.JwtAuthenticationException;
import com.example.busbooking.repository.UserRepository;
import org.junit.jupiter.api.Test;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CurrentUserLoaderTest {
    private final UserRepository userRepository = mock(UserRepository.class);
    private final CurrentUserLoader currentUserLoader = new CurrentUserLoader(userRepository);

    @Test
    void loadsOnlySafeIdentityAndReadsUpdatedRoleEachTime() {
        when(userRepository.findById(42L)).thenReturn(Optional.of(user(UserStatus.ACTIVE, true, RoleName.USER)))
                .thenReturn(Optional.of(user(UserStatus.ACTIVE, true, RoleName.ADMIN)));
        var first = currentUserLoader.loadById(42L);
        assertThat(first.getName()).isEqualTo("42");
        assertThat(first.email()).isEqualTo("hoang@example.com");
        assertThat(first.role()).isEqualTo(RoleName.USER);
        assertThat(first.toString()).doesNotContain("hash-fixture");
        assertThat(currentUserLoader.loadById(42L).role()).isEqualTo(RoleName.ADMIN);
        verify(userRepository, times(2)).findById(42L);
    }

    @Test
    void deniesDeletedInactiveUnverifiedOrMissingRoleAccounts() {
        when(userRepository.findById(42L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> currentUserLoader.loadById(42L)).isInstanceOf(JwtAuthenticationException.class);
        for (UserEntity invalid : new UserEntity[] {user(UserStatus.INACTIVE, true, RoleName.USER),
                user(UserStatus.ACTIVE, false, RoleName.USER), user(UserStatus.ACTIVE, true, null)}) {
            when(userRepository.findById(42L)).thenReturn(Optional.of(invalid));
            assertThatThrownBy(() -> currentUserLoader.loadById(42L)).isInstanceOf(JwtAuthenticationException.class)
                    .hasMessage("Authentication is required");
        }
    }

    @Test
    void deniesInvalidIdsBeforeAccessingRepository() {
        for (Long id : new Long[] {null, 0L, -1L}) {
            assertThatThrownBy(() -> currentUserLoader.loadById(id)).isInstanceOf(JwtAuthenticationException.class);
        }
        verifyNoInteractions(userRepository);
    }

    @Test
    void databaseOutageIsNotDisguisedAsInvalidAuthentication() {
        when(userRepository.findById(42L)).thenThrow(new IllegalStateException("database unavailable"));
        assertThatThrownBy(() -> currentUserLoader.loadById(42L)).isInstanceOf(IllegalStateException.class)
                .hasMessage("database unavailable");
    }

    private UserEntity user(UserStatus status, boolean verified, RoleName role) {
        return new UserEntity(42L, "Hoang", "hoang@example.com", "hash-fixture", "0901234567",
                role == null ? null : new RoleEntity(1L, role), status, verified);
    }
}
