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
    private final UserRepository userRepository = mock(UserRepository.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final BCryptPasswordHasher bCryptPasswordHasher = mock(BCryptPasswordHasher.class);
    private final EmailVerificationService emailVerificationService = mock(EmailVerificationService.class);
    private final BootstrapSuperAdminService bootstrapSuperAdminService = new BootstrapSuperAdminService(
            userRepository, roleRepository, bCryptPasswordHasher, emailVerificationService);
    private final RegisterRequest registerRequest = new RegisterRequest("Root", "root@example.com", "Password123", "0901234567");

    @BeforeEach
    void setup() {
        when(roleRepository.findByName(RoleName.SUPER_ADMIN)).thenReturn(Optional.of(new RoleEntity(3L, RoleName.SUPER_ADMIN)));
        when(bCryptPasswordHasher.hash("Password123")).thenReturn("hash-fixture");
    }

    @Test
    void createsOnlyAnUnverifiedSuperAdminAndSendsOtp() {
        when(emailVerificationService.register(any())).thenAnswer(invocation -> {
            UserEntity pending = invocation.getArgument(0);
            assertThat(pending.getRole().getName()).isEqualTo(RoleName.SUPER_ADMIN);
            assertThat(pending.getStatus()).isEqualTo(UserStatus.ACTIVE);
            assertThat(pending.isEmailVerified()).isFalse();
            assertThat(pending.getPasswordHash()).isEqualTo("hash-fixture");
            return pending;
        });
        assertThat(bootstrapSuperAdminService.bootstrap(registerRequest)).isEqualTo(BootstrapSuperAdminService.Result.CREATED_VERIFICATION_SENT);
    }

    @Test
    void existingSuperAdminIsNotResetReactivatedOrResentEvenIfUnverified() {
        when(userRepository.findByRoleName(RoleName.SUPER_ADMIN)).thenReturn(Optional.of(root(UserStatus.INACTIVE, false)));
        assertThat(bootstrapSuperAdminService.bootstrap(new RegisterRequest(null, " ROOT@EXAMPLE.COM ", null, null)))
                .isEqualTo(BootstrapSuperAdminService.Result.ALREADY_PRESENT);
        verifyNoInteractions(emailVerificationService, bCryptPasswordHasher);
    }

    @Test
    void cannotReplaceTheSuperAdminWithAnotherEmail() {
        when(userRepository.findByRoleName(RoleName.SUPER_ADMIN)).thenReturn(Optional.of(root(UserStatus.ACTIVE, true)));
        assertThatThrownBy(() -> bootstrapSuperAdminService.bootstrap(new RegisterRequest("Root2", "other@example.com", "Password123", "0901234567")))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(emailVerificationService);
    }

    @Test
    void existingOrdinaryAccountIsNeverPromotedOrReset() {
        when(userRepository.findByEmail("root@example.com")).thenReturn(Optional.of(new UserEntity(2L, "User", "root@example.com", "old-hash", "0901234567",
                new RoleEntity(1L, RoleName.USER), UserStatus.ACTIVE, true)));
        assertThatThrownBy(() -> bootstrapSuperAdminService.bootstrap(registerRequest)).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(emailVerificationService, bCryptPasswordHasher);
    }

    @Test
    void missingSeedOrInvalidInputFailsBeforeCreatingAnything() {
        when(roleRepository.findByName(RoleName.SUPER_ADMIN)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> bootstrapSuperAdminService.bootstrap(registerRequest)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> bootstrapSuperAdminService.bootstrap(new RegisterRequest("Root", "bad", "short", "bad")))
                .isInstanceOf(InvalidAuthInputException.class);
        verifyNoInteractions(emailVerificationService);
    }

    @Test
    void concurrentWinnerWithSameEmailIsIdempotent() {
        when(userRepository.findByRoleName(RoleName.SUPER_ADMIN)).thenReturn(Optional.empty(), Optional.of(root(UserStatus.ACTIVE, false)));
        when(emailVerificationService.register(any())).thenThrow(new SuperAdminAlreadyExistsException());
        assertThat(bootstrapSuperAdminService.bootstrap(registerRequest)).isEqualTo(BootstrapSuperAdminService.Result.ALREADY_PRESENT);
    }

    private UserEntity root(UserStatus status, boolean verified) {
        return new UserEntity(1L, "Root", "root@example.com", "old-hash", "0901234567", new RoleEntity(3L, RoleName.SUPER_ADMIN), status, verified);
    }
}
