package com.example.busbooking.service;

import com.example.busbooking.dto.user.response.UserResponse;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.exception.AccountNotEligibleException;
import com.example.busbooking.exception.ForbiddenOperationException;
import com.example.busbooking.exception.InvalidAuthInputException;
import com.example.busbooking.exception.InvalidCredentialsException;
import com.example.busbooking.exception.ResourceNotFoundException;
import com.example.busbooking.repository.RoleManagementRepository;
import com.example.busbooking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RoleManagementService {
    private final UserRepository userRepository;
    private final RoleManagementRepository roleManagementRepository;

    @Transactional
    @CacheEvict(cacheNames = "principals", cacheManager = "principalRedisCacheManager", key = "#targetId")
    public UserResponse changeRole(Long actorId, Long targetId, RoleName role) {
        if (actorId == null || actorId <= 0) { throw new InvalidCredentialsException(); }
        var actor = roleManagementRepository.lockAccount(actorId).orElseThrow(InvalidCredentialsException::new);
        if (!actor.active() || !actor.verified()) { throw new InvalidCredentialsException(); }
        if (actor.role() != RoleName.SUPER_ADMIN) { throw new ForbiddenOperationException(); }
        if (targetId == null || targetId <= 0) { throw new InvalidAuthInputException("userId", "A positive user ID is required"); }
        if (role != RoleName.USER && role != RoleName.ADMIN) {
            throw new InvalidAuthInputException("role", "Only USER or ADMIN can be assigned");
        }
        var target = roleManagementRepository.lockAccount(targetId).orElseThrow(ResourceNotFoundException::new);
        if (target.role() == RoleName.SUPER_ADMIN) { throw new ForbiddenOperationException(); }
        if (role == RoleName.ADMIN && (!target.active() || !target.verified())) {
            throw new AccountNotEligibleException();
        }
        if (target.role() != role && roleManagementRepository.updateRole(targetId, role) != 1) {
            throw new IllegalStateException("Required managed role is missing");
        }
        return userRepository.findById(targetId).map(UserResponse::from).orElseThrow(ResourceNotFoundException::new);
    }
}
