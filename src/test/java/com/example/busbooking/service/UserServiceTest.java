package com.example.busbooking.service;

import com.example.busbooking.dto.user.request.UpdateProfileRequest;
import com.example.busbooking.entity.RoleEntity;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.InvalidAuthInputException;
import com.example.busbooking.exception.InvalidCredentialsException;
import com.example.busbooking.repository.UserRepository;
import org.junit.jupiter.api.Test;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class UserServiceTest {
    private final UserRepository users = mock(UserRepository.class);
    private final UserService service = new UserService(users);

    @Test
    void updatesOnlyNameAndPhoneOfAnEligibleUser() {
        UserEntity stored = user(UserStatus.ACTIVE, true);
        when(users.findById(1L)).thenReturn(Optional.of(stored));
        when(users.updateProfile(1L, "Hoang Updated", "0901234567", UserStatus.ACTIVE)).thenReturn(1);
        var result = service.updateProfile(1L, new UpdateProfileRequest(" Hoang Updated ", "+84901234567"));
        assertThat(result.id()).isEqualTo(1L);
        assertThat(result.toString()).doesNotContain("hash-fixture");
        verify(users).updateProfile(1L, "Hoang Updated", "0901234567", UserStatus.ACTIVE);
        verify(users, never()).save(any());
    }

    @Test
    void rejectsInvalidDataAndMissingFields() {
        for (UpdateProfileRequest invalid : new UpdateProfileRequest[] {null,
                new UpdateProfileRequest(null, "0901234567"), new UpdateProfileRequest("Hoang", null),
                new UpdateProfileRequest(" ", "0901234567"), new UpdateProfileRequest("Hoang", "+14155552671")}) {
            assertThatThrownBy(() -> service.updateProfile(1L, invalid)).isInstanceOf(InvalidAuthInputException.class);
        }
        verifyNoInteractions(users);
    }

    @Test
    void deniesMissingInactiveOrUnverifiedAccounts() {
        when(users.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getProfile(1L)).isInstanceOf(InvalidCredentialsException.class);
        for (UserEntity invalid : new UserEntity[] {user(UserStatus.INACTIVE, true), user(UserStatus.ACTIVE, false)}) {
            when(users.findById(1L)).thenReturn(Optional.of(invalid));
            assertThatThrownBy(() -> service.getProfile(1L)).isInstanceOf(InvalidCredentialsException.class);
        }
        assertThatThrownBy(() -> service.getProfile(null)).isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void revokedAccountIsNotReactivatedByUpdate() {
        when(users.updateProfile(1L, "Hoang", "0901234567", UserStatus.ACTIVE)).thenReturn(0);
        assertThatThrownBy(() -> service.updateProfile(1L, new UpdateProfileRequest("Hoang", "0901234567")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(users, never()).save(any());
    }

    @Test
    void databaseFailureRemainsAnInfrastructureError() {
        when(users.findById(1L)).thenThrow(new IllegalStateException("database unavailable"));
        assertThatThrownBy(() -> service.getProfile(1L)).isInstanceOf(IllegalStateException.class);
    }

    private UserEntity user(UserStatus status, boolean verified) {
        return new UserEntity(1L, "Hoang", "hoang@example.com", "hash-fixture", "0901234567",
                new RoleEntity(1L, RoleName.USER), status, verified);
    }
}
