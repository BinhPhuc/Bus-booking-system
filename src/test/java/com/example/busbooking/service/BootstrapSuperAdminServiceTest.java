package com.example.busbooking.service;

import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.entity.RoleEntity;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.InvalidAuthInputException;
import com.example.busbooking.exception.SuperAdminAlreadyExistsException;
import com.example.busbooking.repository.RoleRepository;
import com.example.busbooking.repository.UserRepository;
import com.example.busbooking.security.BCryptPasswordHasher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class BootstrapSuperAdminServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final BCryptPasswordHasher passwords = mock(BCryptPasswordHasher.class);
    private final EmailVerificationService verification = mock(EmailVerificationService.class);
    private final BootstrapSuperAdminService bootstrap = new BootstrapSuperAdminService(users, roles, passwords, verification);
    private final RegisterRequest request = new RegisterRequest("Root", "root@example.com", "Password123", "0901234567");

    @BeforeEach
    void setup() {
        when(roles.findByName(RoleName.SUPER_ADMIN)).thenReturn(Optional.of(new RoleEntity(3L, RoleName.SUPER_ADMIN)));
        when(passwords.hash("Password123")).thenReturn("hash-fixture");
    }

    @Test
    void createsOnlyAnUnverifiedSuperAdminAndSendsOtp() {
        when(verification.register(any())).thenAnswer(invocation -> {
            UserEntity pending = invocation.getArgument(0);
            assertThat(pending.getRole().getName()).isEqualTo(RoleName.SUPER_ADMIN);
            assertThat(pending.getStatus()).isEqualTo(UserStatus.ACTIVE);
            assertThat(pending.isEmailVerified()).isFalse();
            assertThat(pending.getPasswordHash()).isEqualTo("hash-fixture");
            return pending;
        });
        assertThat(bootstrap.bootstrap(request)).isEqualTo(BootstrapSuperAdminService.Result.CREATED_VERIFICATION_SENT);
    }

    @Test
    void existingSuperAdminIsNotResetReactivatedOrResentEvenIfUnverified() {
        when(users.findByRoleName(RoleName.SUPER_ADMIN)).thenReturn(Optional.of(root(UserStatus.INACTIVE, false)));
        assertThat(bootstrap.bootstrap(new RegisterRequest(null, " ROOT@EXAMPLE.COM ", null, null)))
                .isEqualTo(BootstrapSuperAdminService.Result.ALREADY_PRESENT);
        verifyNoInteractions(verification, passwords);
    }

    @Test
    void cannotReplaceTheSuperAdminWithAnotherEmail() {
        when(users.findByRoleName(RoleName.SUPER_ADMIN)).thenReturn(Optional.of(root(UserStatus.ACTIVE, true)));
        assertThatThrownBy(() -> bootstrap.bootstrap(new RegisterRequest("Root2", "other@example.com", "Password123", "0901234567")))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(verification);
    }

    @Test
    void existingOrdinaryAccountIsNeverPromotedOrReset() {
        when(users.findByEmail("root@example.com")).thenReturn(Optional.of(new UserEntity(2L, "User", "root@example.com", "old-hash", "0901234567",
                new RoleEntity(1L, RoleName.USER), UserStatus.ACTIVE, true)));
        assertThatThrownBy(() -> bootstrap.bootstrap(request)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(verification, passwords);
    }

    @Test
    void missingSeedOrInvalidInputFailsBeforeCreatingAnything() {
        when(roles.findByName(RoleName.SUPER_ADMIN)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> bootstrap.bootstrap(request)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> bootstrap.bootstrap(new RegisterRequest("Root", "bad", "short", "bad")))
                .isInstanceOf(InvalidAuthInputException.class);
        verifyNoInteractions(verification);
    }

    @Test
    void concurrentWinnerWithSameEmailIsIdempotent() {
        when(users.findByRoleName(RoleName.SUPER_ADMIN)).thenReturn(Optional.empty(), Optional.of(root(UserStatus.ACTIVE, false)));
        when(verification.register(any())).thenThrow(new SuperAdminAlreadyExistsException());
        assertThat(bootstrap.bootstrap(request)).isEqualTo(BootstrapSuperAdminService.Result.ALREADY_PRESENT);
    }

    private UserEntity root(UserStatus status, boolean verified) {
        return new UserEntity(1L, "Root", "root@example.com", "old-hash", "0901234567", new RoleEntity(3L, RoleName.SUPER_ADMIN), status, verified);
    }
}
