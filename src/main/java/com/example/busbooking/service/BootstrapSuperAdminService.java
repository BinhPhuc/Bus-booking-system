package com.example.busbooking.service;

import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.DuplicateEmailException;
import com.example.busbooking.exception.SuperAdminAlreadyExistsException;
import com.example.busbooking.repository.RoleRepository;
import com.example.busbooking.repository.UserRepository;
import com.example.busbooking.security.BCryptPasswordHasher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BootstrapSuperAdminService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final BCryptPasswordHasher bCryptPasswordHasher;
    private final EmailVerificationService emailVerificationService;

    public Result bootstrap(RegisterRequest registerRequest) {
        if (registerRequest == null) {
            throw new IllegalStateException("Super admin bootstrap configuration is required");
        }
        String email = AuthInputPolicy.email(registerRequest.email());
        var existing = userRepository.findByRoleName(RoleName.SUPER_ADMIN);
        if (existing.isPresent()) {
            if (!existing.get().getEmail().equals(email)) {
                throw new IllegalStateException("A super admin already exists; bootstrap cannot replace it");
            }
            return Result.ALREADY_PRESENT;
        }
        if (userRepository.findByEmail(email).isPresent()) {
            throw new IllegalStateException("Bootstrap cannot promote or reset an existing account");
        }
        String name = AuthInputPolicy.fullName(registerRequest.fullName());
        String phone = AuthInputPolicy.phone(registerRequest.phone());
        AuthInputPolicy.registrationPassword(registerRequest.password());
        var roleEntity = roleRepository.findByName(RoleName.SUPER_ADMIN)
                .orElseThrow(() -> new IllegalStateException("Required SUPER_ADMIN role is missing"));
        UserEntity userEntity = new UserEntity(null, name, email, bCryptPasswordHasher.hash(registerRequest.password()),
                phone, roleEntity, UserStatus.ACTIVE, false);
        try {
            emailVerificationService.register(userEntity);
            return Result.CREATED_VERIFICATION_SENT;
        } catch (DuplicateEmailException | SuperAdminAlreadyExistsException concurrentCreation) {
            var winner = userRepository.findByRoleName(RoleName.SUPER_ADMIN);
            if (winner.isPresent() && winner.get().getEmail().equals(email)) { return Result.ALREADY_PRESENT; }
            throw new IllegalStateException("Bootstrap cannot replace a super admin or promote an existing account");
        }
    }

    public enum Result { CREATED_VERIFICATION_SENT, ALREADY_PRESENT }
}
