package com.example.busbooking.service;

import com.example.busbooking.entity.RoleEntity;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.AccountNotEligibleException;
import com.example.busbooking.exception.ForbiddenOperationException;
import com.example.busbooking.exception.InvalidAuthInputException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.repository.RoleManagementRepository.Account;
import com.example.busbooking.repository.RoleManagementRepository;
import com.example.busbooking.repository.UserRepository;
import org.junit.jupiter.api.Test;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class RoleManagementServiceTest {
    private final UserRepository userRepository = mock(UserRepository.class);
    private final RoleManagementRepository roleManagementRepository = mock(RoleManagementRepository.class);
    private final RoleManagementService roleManagementService = new RoleManagementService(userRepository, roleManagementRepository);

    @Test
    void superAdminPromotesVerifiedActiveUserAndCanDemoteAdmin() {
        when(roleManagementRepository.lockAccount(1L)).thenReturn(Optional.of(new Account(true, true, RoleName.SUPER_ADMIN)));
        when(roleManagementRepository.lockAccount(2L)).thenReturn(Optional.of(new Account(true, true, RoleName.USER)));
        when(roleManagementRepository.updateRole(2L, RoleName.ADMIN)).thenReturn(1);
        when(userRepository.findById(2L)).thenReturn(Optional.of(user(2L, RoleName.ADMIN, UserStatus.ACTIVE, true)));
        assertThat(roleManagementService.changeRole(1L, 2L, RoleName.ADMIN).role()).isEqualTo(RoleName.ADMIN);
        var order = inOrder(roleManagementRepository, userRepository);
        order.verify(roleManagementRepository).lockAccount(1L);
        order.verify(roleManagementRepository).lockAccount(2L);
        order.verify(roleManagementRepository).updateRole(2L, RoleName.ADMIN);
        order.verify(userRepository).findById(2L);

        when(roleManagementRepository.lockAccount(2L)).thenReturn(Optional.of(new Account(false, false, RoleName.ADMIN)));
        when(roleManagementRepository.updateRole(2L, RoleName.USER)).thenReturn(1);
        when(userRepository.findById(2L)).thenReturn(Optional.of(user(2L, RoleName.USER, UserStatus.INACTIVE, false)));
        assertThat(roleManagementService.changeRole(1L, 2L, RoleName.USER).role()).isEqualTo(RoleName.USER);
    }

    @Test
    void assigningTheCurrentRoleSkipsTheWrite() {
        when(roleManagementRepository.lockAccount(1L)).thenReturn(Optional.of(new Account(true, true, RoleName.SUPER_ADMIN)));
        when(roleManagementRepository.lockAccount(2L)).thenReturn(Optional.of(new Account(true, true, RoleName.USER)));
        when(userRepository.findById(2L)).thenReturn(Optional.of(user(2L, RoleName.USER, UserStatus.ACTIVE, true)));
        assertThat(roleManagementService.changeRole(1L, 2L, RoleName.USER).role()).isEqualTo(RoleName.USER);
        verify(roleManagementRepository, never()).updateRole(anyLong(), any());
    }

    @Test
    void ordinaryAdminOrUserCannotManageRoles() {
        for (RoleName role : new RoleName[] {RoleName.USER, RoleName.ADMIN}) {
            when(roleManagementRepository.lockAccount(1L)).thenReturn(Optional.of(new Account(true, true, role)));
            assertThatThrownBy(() -> roleManagementService.changeRole(1L, 2L, RoleName.ADMIN)).isInstanceOf(ForbiddenOperationException.class);
        }
        verify(roleManagementRepository, never()).updateRole(anyLong(), any());
        verifyNoInteractions(userRepository);
    }

    @Test
    void cannotAssignSuperAdminOrChangeTheSuperAdminsOwnRole() {
        var root = new Account(true, true, RoleName.SUPER_ADMIN);
        when(roleManagementRepository.lockAccount(1L)).thenReturn(Optional.of(root));
        assertThatThrownBy(() -> roleManagementService.changeRole(1L, 2L, RoleName.SUPER_ADMIN)).isInstanceOf(InvalidAuthInputException.class);
        assertThatThrownBy(() -> roleManagementService.changeRole(1L, 1L, RoleName.USER)).isInstanceOf(ForbiddenOperationException.class);
        verify(roleManagementRepository, never()).updateRole(anyLong(), any());
        verifyNoInteractions(userRepository);
    }

    @Test
    void promotionRequiresActiveAndVerifiedTarget() {
        when(roleManagementRepository.lockAccount(1L)).thenReturn(Optional.of(new Account(true, true, RoleName.SUPER_ADMIN)));
        for (var target : new Account[] {new Account(false, true, RoleName.USER), new Account(true, false, RoleName.USER)}) {
            when(roleManagementRepository.lockAccount(2L)).thenReturn(Optional.of(target));
            assertThatThrownBy(() -> roleManagementService.changeRole(1L, 2L, RoleName.ADMIN)).isInstanceOf(AccountNotEligibleException.class);
        }
        verify(roleManagementRepository, never()).updateRole(anyLong(), any());
        verifyNoInteractions(userRepository);
    }

    @Test
    void missingTargetAndInvalidIdAreDifferentFromInsufficientPermission() {
        when(roleManagementRepository.lockAccount(1L)).thenReturn(Optional.of(new Account(true, true, RoleName.SUPER_ADMIN)));
        assertThatThrownBy(() -> roleManagementService.changeRole(1L, 99L, RoleName.ADMIN)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> roleManagementService.changeRole(1L, 0L, RoleName.ADMIN)).isInstanceOf(InvalidAuthInputException.class);
    }

    private UserEntity user(Long id, RoleName role, UserStatus status, boolean verified) {
        return new UserEntity(id, "Hoang", "u" + id + "@example.com", "hash-fixture", "0901234567",
                new RoleEntity(1L, role), status, verified);
    }
}
