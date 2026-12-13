package com.example.busbooking.service;

import com.example.busbooking.dto.auth.request.LoginRequest;
import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.entity.RoleEntity;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.DuplicateEmailException;
import com.example.busbooking.exception.InvalidAuthInputException;
import com.example.busbooking.exception.InvalidCredentialsException;
import com.example.busbooking.repository.RoleRepository;
import com.example.busbooking.repository.UserRepository;
import com.example.busbooking.security.BCryptPasswordHasher;
import com.example.busbooking.security.IssuedToken;
import com.example.busbooking.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AuthServiceTest {
    private final UserRepository userRepository = mock(UserRepository.class);
    private final RoleRepository roleRepository = mock(RoleRepository.class);
    private final BCryptPasswordHasher bCryptPasswordHasher = mock(BCryptPasswordHasher.class);
    private final JwtService jwtService = mock(JwtService.class);
    private final EmailVerificationService emailVerificationService = mock(EmailVerificationService.class);
    private AuthService authService;
    private final RoleEntity roleEntity = new RoleEntity(1L, RoleName.USER);

    @BeforeEach
    void setUp() {
        when(bCryptPasswordHasher.hash(anyString())).thenReturn("hash-fixture");
        authService = new AuthService(userRepository, roleRepository, bCryptPasswordHasher, jwtService, emailVerificationService);
        when(roleRepository.findByName(RoleName.USER)).thenReturn(Optional.of(roleEntity));
    }

    @Test
    void registersUserWithNormalizedContactAndUnverifiedEmail() {
        when(emailVerificationService.register(any())).thenAnswer(invocation -> {
            UserEntity pending = invocation.getArgument(0);
            assertThat(pending.getEmail()).isEqualTo("hoang@example.com");
            assertThat(pending.getFullName()).isEqualTo("Nguyễn Văn Huy Hoàng");
            assertThat(pending.getPhone()).isEqualTo("0901234567");
            assertThat(pending.getStatus()).isEqualTo(UserStatus.ACTIVE);
            assertThat(pending.isEmailVerified()).isFalse();
            assertThat(pending.getRole().getName()).isEqualTo(RoleName.USER);
            assertThat(pending.getPasswordHash()).isEqualTo("hash-fixture");
            return pending;
        });
        var userResponse = authService.register(new RegisterRequest(" Nguyễn Văn Huy Hoàng ",
                " Hoang@Example.COM ", " Password!123 ", "+84901234567"));
        assertThat(userResponse.emailVerified()).isFalse();
        assertThat(userResponse.toString()).doesNotContain("hash-fixture", "Password!123");
        verify(bCryptPasswordHasher).hash(" Password!123 ");
        verifyNoInteractions(jwtService);
    }

    @Test
    void rejectsDuplicateBeforeHashingOrSending() {
        when(userRepository.existsByEmail("hoang@example.com")).thenReturn(true);
        assertThatThrownBy(() -> authService.register(validRegistration())).isInstanceOf(DuplicateEmailException.class);
        verifyNoInteractions(emailVerificationService, jwtService);
        verify(bCryptPasswordHasher, times(1)).hash(anyString()); // Only the constructor dummy hash.
    }

    @Test
    void missingSeedIsASystemError() {
        when(roleRepository.findByName(RoleName.USER)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.register(validRegistration())).isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(emailVerificationService, jwtService);
    }

    @Test
    void rejectsInvalidRegistrationFieldsBeforePersistence() {
        for (RegisterRequest invalid : new RegisterRequest[] {
                new RegisterRequest(" ", "hoang@example.com", "Password123", "0901234567"),
                new RegisterRequest("Hoang", "bad-email", "Password123", "0901234567"),
                new RegisterRequest("Hoang", "hoang@example.com", "short", "0901234567"),
                new RegisterRequest("Hoang", "hoang@example.com", "a".repeat(73), "0901234567"),
                new RegisterRequest("Hoang", "hoang@example.com", "Password123", "+14155552671"),
                new RegisterRequest("Hoang", "hoang@example.com", "Password123", "0123456789"),
                new RegisterRequest("Hoang", "hoang@example.com", "Password123", null) }) {
            assertThatThrownBy(() -> authService.register(invalid)).isInstanceOf(InvalidAuthInputException.class);
        }
        assertThatThrownBy(() -> authService.register(null)).isInstanceOf(InvalidAuthInputException.class);
        verifyNoInteractions(userRepository, emailVerificationService, jwtService);
    }

    @Test
    void acceptsVietnameseLandlineAndUnicodePassword() {
        when(emailVerificationService.register(any())).thenAnswer(invocation -> invocation.getArgument(0));
        assertThat(authService.register(new RegisterRequest("Hoang", "hoang@example.com",
                "ắ".repeat(24), "+842412345678")).phone()).isEqualTo("02412345678");
    }

    @Test
    void logsInOnlyVerifiedActiveUserAndUsesSeconds() {
        when(userRepository.findByEmail("hoang@example.com")).thenReturn(Optional.of(user(UserStatus.ACTIVE, true)));
        when(bCryptPasswordHasher.matches("Password123", "hash-fixture")).thenReturn(true);
        when(jwtService.issue(10L)).thenReturn(new IssuedToken("test-only-token", 3600));
        var loginResponse = authService.login(new LoginRequest(" HOANG@EXAMPLE.COM ", "Password123"));
        assertThat(loginResponse.expiresIn()).isEqualTo(3600);
        assertThat(loginResponse.user().id()).isEqualTo(10L);
        assertThat(loginResponse.toString()).doesNotContain("test-only-token", "hash-fixture");
        verify(jwtService).issue(10L);
    }

    @Test
    void deniesWrongPasswordAndDoesNotIssueToken() {
        when(userRepository.findByEmail("hoang@example.com")).thenReturn(Optional.of(user(UserStatus.ACTIVE, true)));
        assertThatThrownBy(() -> authService.login(new LoginRequest("hoang@example.com", "wrong")))
                .isInstanceOf(InvalidCredentialsException.class).hasMessage("Invalid email or password");
        verifyNoInteractions(jwtService);
    }

    @Test
    void deniesInactiveOrUnverifiedWithTheSameMessage() {
        when(bCryptPasswordHasher.matches(anyString(), anyString())).thenReturn(true);
        for (UserEntity blocked : new UserEntity[] { user(UserStatus.INACTIVE, true), user(UserStatus.ACTIVE, false) }) {
            when(userRepository.findByEmail("hoang@example.com")).thenReturn(Optional.of(blocked));
            assertThatThrownBy(() -> authService.login(new LoginRequest("hoang@example.com", "Password123")))
                    .isInstanceOf(InvalidCredentialsException.class).hasMessage("Invalid email or password");
        }
        verifyNoInteractions(jwtService);
    }

    @Test
    void comparesAgainstCachedDummyHashForUnknownEmail() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.login(new LoginRequest("missing@example.com", "Password123")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(bCryptPasswordHasher).matches("Password123", "hash-fixture");
        verify(bCryptPasswordHasher, times(1)).hash(anyString());
        verifyNoInteractions(jwtService);
    }

    @Test
    void doesNotDisguiseDatabaseOrTokenProviderOutagesAsInvalidCredentials() {
        when(userRepository.findByEmail("hoang@example.com")).thenThrow(new IllegalStateException("database unavailable"));
        assertThatThrownBy(() -> authService.login(new LoginRequest("hoang@example.com", "Password123")))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(jwtService);
    }

    @Test
    void tokenProviderFailureRemainsASystemError() {
        when(userRepository.findByEmail("hoang@example.com")).thenReturn(Optional.of(user(UserStatus.ACTIVE, true)));
        when(bCryptPasswordHasher.matches("Password123", "hash-fixture")).thenReturn(true);
        when(jwtService.issue(10L)).thenThrow(new IllegalStateException("token provider unavailable"));
        assertThatThrownBy(() -> authService.login(new LoginRequest("hoang@example.com", "Password123")))
                .isInstanceOf(IllegalStateException.class).hasMessage("token provider unavailable");
    }

    @Test
    void rejectsMissingOrMalformedLoginWithoutIssuingTokens() {
        assertThatThrownBy(() -> authService.login(null)).isInstanceOf(InvalidCredentialsException.class);
        assertThatThrownBy(() -> authService.login(new LoginRequest("invalid", "Password123")))
                .isInstanceOf(InvalidCredentialsException.class);
        verifyNoInteractions(jwtService);
    }

    @Test
    void sensitiveRequestsAndTokenResultsAreRedacted() {
        assertThat(validRegistration().toString()).doesNotContain("Password123");
        assertThat(new LoginRequest("hoang@example.com", "Password123").toString()).doesNotContain("Password123");
        assertThat(new com.example.busbooking.dto.auth.request.VerifyEmailRequest("hoang@example.com", "123456").toString())
                .doesNotContain("123456");
        assertThat(new IssuedToken("secret-token", 60).toString()).doesNotContain("secret-token");
    }

    private RegisterRequest validRegistration() {
        return new RegisterRequest("Hoang", "hoang@example.com", "Password123", "0901234567");
    }

    private UserEntity user(UserStatus status, boolean verified) {
        return new UserEntity(10L, "Hoang", "hoang@example.com", "hash-fixture", "0901234567",
                roleEntity, status, verified);
    }
}
