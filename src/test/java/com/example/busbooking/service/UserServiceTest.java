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
    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserService userService = new UserService(userRepository);

    @Test
    void updatesOnlyNameAndPhoneOfAnEligibleUser() {
        UserEntity stored = user(UserStatus.ACTIVE, true);
        when(userRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(userRepository.updateProfile(1L, "Hoang Updated", "0901234567", UserStatus.ACTIVE)).thenReturn(1);
        var userResponse = userService.updateProfile(1L, new UpdateProfileRequest(" Hoang Updated ", "+84901234567"));
        assertThat(userResponse.id()).isEqualTo(1L);
        assertThat(userResponse.toString()).doesNotContain("hash-fixture");
        verify(userRepository).updateProfile(1L, "Hoang Updated", "0901234567", UserStatus.ACTIVE);
        verify(userRepository, never()).save(any());
    }

    @Test
    void rejectsInvalidDataAndMissingFields() {
        for (UpdateProfileRequest invalid : new UpdateProfileRequest[] {null,
                new UpdateProfileRequest(null, "0901234567"), new UpdateProfileRequest("Hoang", null),
                new UpdateProfileRequest(" ", "0901234567"), new UpdateProfileRequest("Hoang", "+14155552671")}) {
            assertThatThrownBy(() -> userService.updateProfile(1L, invalid)).isInstanceOf(InvalidAuthInputException.class);
        }
        verifyNoInteractions(userRepository);
    }

    @Test
    void deniesMissingInactiveOrUnverifiedAccounts() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.getProfile(1L)).isInstanceOf(InvalidCredentialsException.class);
        for (UserEntity invalid : new UserEntity[] {user(UserStatus.INACTIVE, true), user(UserStatus.ACTIVE, false)}) {
            when(userRepository.findById(1L)).thenReturn(Optional.of(invalid));
            assertThatThrownBy(() -> userService.getProfile(1L)).isInstanceOf(InvalidCredentialsException.class);
        }
        assertThatThrownBy(() -> userService.getProfile(null)).isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void revokedAccountIsNotReactivatedByUpdate() {
        when(userRepository.updateProfile(1L, "Hoang", "0901234567", UserStatus.ACTIVE)).thenReturn(0);
        assertThatThrownBy(() -> userService.updateProfile(1L, new UpdateProfileRequest("Hoang", "0901234567")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void databaseFailureRemainsAnInfrastructureError() {
        when(userRepository.findById(1L)).thenThrow(new IllegalStateException("database unavailable"));
        assertThatThrownBy(() -> userService.getProfile(1L)).isInstanceOf(IllegalStateException.class);
    }

    private UserEntity user(UserStatus status, boolean verified) {
        return new UserEntity(1L, "Hoang", "hoang@example.com", "hash-fixture", "0901234567",
                new RoleEntity(1L, RoleName.USER), status, verified);
    }
}
