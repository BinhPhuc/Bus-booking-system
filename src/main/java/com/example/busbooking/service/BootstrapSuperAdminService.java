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
import org.springframework.stereotype.Service;

@Service
public class BootstrapSuperAdminService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final BCryptPasswordHasher passwords;
    private final EmailVerificationService verification;

    public BootstrapSuperAdminService(UserRepository users, RoleRepository roles,
            BCryptPasswordHasher passwords, EmailVerificationService verification) {
        this.users = users;
        this.roles = roles;
        this.passwords = passwords;
        this.verification = verification;
    }

    public Result bootstrap(RegisterRequest request) {
        if (request == null) { throw new IllegalStateException("Super admin bootstrap configuration is required"); }
        String email = AuthInputPolicy.email(request.email());
        var existing = users.findByRoleName(RoleName.SUPER_ADMIN);
        if (existing.isPresent()) {
            if (!existing.get().getEmail().equals(email)) {
                throw new IllegalStateException("A super admin already exists; bootstrap cannot replace it");
            }
            return Result.ALREADY_PRESENT;
        }
        if (users.findByEmail(email).isPresent()) {
            throw new IllegalStateException("Bootstrap cannot promote or reset an existing account");
        }
        String name = AuthInputPolicy.fullName(request.fullName());
        String phone = AuthInputPolicy.phone(request.phone());
        AuthInputPolicy.registrationPassword(request.password());
        var role = roles.findByName(RoleName.SUPER_ADMIN)
                .orElseThrow(() -> new IllegalStateException("Required SUPER_ADMIN role is missing"));
        UserEntity pending = new UserEntity(null, name, email, passwords.hash(request.password()), phone,
                role, UserStatus.ACTIVE, false);
        try {
            verification.register(pending);
            return Result.CREATED_VERIFICATION_SENT;
        } catch (DuplicateEmailException | SuperAdminAlreadyExistsException concurrentCreation) {
            var winner = users.findByRoleName(RoleName.SUPER_ADMIN);
            if (winner.isPresent() && winner.get().getEmail().equals(email)) { return Result.ALREADY_PRESENT; }
            throw new IllegalStateException("Bootstrap cannot replace a super admin or promote an existing account");
        }
    }

    public enum Result { CREATED_VERIFICATION_SENT, ALREADY_PRESENT }
}
