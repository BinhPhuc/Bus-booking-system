package com.example.busbooking.service;

import com.example.busbooking.cache.PrincipalCache;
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
    private final UserRepository users = mock(UserRepository.class);
    private final RoleManagementRepository roles = mock(RoleManagementRepository.class);
    private final PrincipalCache principals = mock(PrincipalCache.class);
    private final RoleManagementService service = new RoleManagementService(users, roles, principals);

    @Test
    void superAdminPromotesVerifiedActiveUserAndCanDemoteAdmin() {
        when(roles.lockAccount(1L)).thenReturn(Optional.of(new Account(true, true, RoleName.SUPER_ADMIN)));
        when(roles.lockAccount(2L)).thenReturn(Optional.of(new Account(true, true, RoleName.USER)));
        when(roles.updateRole(2L, RoleName.ADMIN)).thenReturn(1);
        when(users.findById(2L)).thenReturn(Optional.of(user(2L, RoleName.ADMIN, UserStatus.ACTIVE, true)));
        assertThat(service.changeRole(1L, 2L, RoleName.ADMIN).role()).isEqualTo(RoleName.ADMIN);
        var order = inOrder(roles, users);
        order.verify(roles).lockAccount(1L);
        order.verify(roles).lockAccount(2L);
        order.verify(roles).updateRole(2L, RoleName.ADMIN);
        order.verify(users).findById(2L);

        when(roles.lockAccount(2L)).thenReturn(Optional.of(new Account(false, false, RoleName.ADMIN)));
        when(roles.updateRole(2L, RoleName.USER)).thenReturn(1);
        when(users.findById(2L)).thenReturn(Optional.of(user(2L, RoleName.USER, UserStatus.INACTIVE, false)));
        assertThat(service.changeRole(1L, 2L, RoleName.USER).role()).isEqualTo(RoleName.USER);
        verify(principals, times(2)).evictAfterCommit(2L);
    }

    @Test
    void assigningTheCurrentRoleSkipsTheWrite() {
        when(roles.lockAccount(1L)).thenReturn(Optional.of(new Account(true, true, RoleName.SUPER_ADMIN)));
        when(roles.lockAccount(2L)).thenReturn(Optional.of(new Account(true, true, RoleName.USER)));
        when(users.findById(2L)).thenReturn(Optional.of(user(2L, RoleName.USER, UserStatus.ACTIVE, true)));
        assertThat(service.changeRole(1L, 2L, RoleName.USER).role()).isEqualTo(RoleName.USER);
        verify(roles, never()).updateRole(anyLong(), any());
        verifyNoInteractions(principals);
    }

    @Test
    void ordinaryAdminOrUserCannotManageRoles() {
        for (RoleName role : new RoleName[] {RoleName.USER, RoleName.ADMIN}) {
            when(roles.lockAccount(1L)).thenReturn(Optional.of(new Account(true, true, role)));
            assertThatThrownBy(() -> service.changeRole(1L, 2L, RoleName.ADMIN)).isInstanceOf(ForbiddenOperationException.class);
        }
        verify(roles, never()).updateRole(anyLong(), any());
        verifyNoInteractions(users);
    }

    @Test
    void cannotAssignSuperAdminOrChangeTheSuperAdminsOwnRole() {
        var root = new Account(true, true, RoleName.SUPER_ADMIN);
        when(roles.lockAccount(1L)).thenReturn(Optional.of(root));
        assertThatThrownBy(() -> service.changeRole(1L, 2L, RoleName.SUPER_ADMIN)).isInstanceOf(InvalidAuthInputException.class);
        assertThatThrownBy(() -> service.changeRole(1L, 1L, RoleName.USER)).isInstanceOf(ForbiddenOperationException.class);
        verify(roles, never()).updateRole(anyLong(), any());
        verifyNoInteractions(users);
    }

    @Test
    void promotionRequiresActiveAndVerifiedTarget() {
        when(roles.lockAccount(1L)).thenReturn(Optional.of(new Account(true, true, RoleName.SUPER_ADMIN)));
        for (var target : new Account[] {new Account(false, true, RoleName.USER), new Account(true, false, RoleName.USER)}) {
            when(roles.lockAccount(2L)).thenReturn(Optional.of(target));
            assertThatThrownBy(() -> service.changeRole(1L, 2L, RoleName.ADMIN)).isInstanceOf(AccountNotEligibleException.class);
        }
        verify(roles, never()).updateRole(anyLong(), any());
        verifyNoInteractions(users);
    }

    @Test
    void missingTargetAndInvalidIdAreDifferentFromInsufficientPermission() {
        when(roles.lockAccount(1L)).thenReturn(Optional.of(new Account(true, true, RoleName.SUPER_ADMIN)));
        assertThatThrownBy(() -> service.changeRole(1L, 99L, RoleName.ADMIN)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.changeRole(1L, 0L, RoleName.ADMIN)).isInstanceOf(InvalidAuthInputException.class);
    }

    private UserEntity user(Long id, RoleName role, UserStatus status, boolean verified) {
        return new UserEntity(id, "Hoang", "u" + id + "@example.com", "hash-fixture", "0901234567",
                new RoleEntity(1L, role), status, verified);
    }
}
