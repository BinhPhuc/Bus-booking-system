package com.example.busbooking.service;

import com.example.busbooking.dto.auth.request.LoginRequest;
import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.dto.auth.response.CurrentUserResponse;
import com.example.busbooking.dto.auth.response.LoginResponse;
import com.example.busbooking.dto.user.response.UserResponse;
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
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final BCryptPasswordHasher bCryptPasswordHasher;
    private final JwtService jwtService;
    private final EmailVerificationService emailVerificationService;
    private final String dummyHash;

    public AuthService(UserRepository userRepository, RoleRepository roleRepository,
                       BCryptPasswordHasher bCryptPasswordHasher, JwtService jwtService,
                       EmailVerificationService emailVerificationService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.bCryptPasswordHasher = bCryptPasswordHasher;
        this.jwtService = jwtService;
        this.emailVerificationService = emailVerificationService;
        this.dummyHash = bCryptPasswordHasher.hash("dummy-password-comparison-only");
    }

    public UserResponse register(RegisterRequest registerRequest) {
        if (registerRequest == null) {
            throw new InvalidAuthInputException("request", "Registration data is required");
        }
        String email = AuthInputPolicy.email(registerRequest.email());
        String name = AuthInputPolicy.fullName(registerRequest.fullName());
        String phone = AuthInputPolicy.phone(registerRequest.phone());
        AuthInputPolicy.registrationPassword(registerRequest.password());
        if (userRepository.existsByEmail(email)) { throw new DuplicateEmailException(); }
        var roleEntity = roleRepository.findByName(RoleName.USER)
                .orElseThrow(() -> new IllegalStateException("Required USER role is missing"));
        UserEntity userEntity = new UserEntity(null, name, email, bCryptPasswordHasher.hash(registerRequest.password()),
                phone, roleEntity, UserStatus.ACTIVE, false);
        return UserResponse.from(emailVerificationService.register(userEntity));
    }

    public CurrentUserResponse currentUser(Long userId) {
        if (userId == null || userId <= 0) { throw new InvalidCredentialsException(); }
        UserEntity userEntity = userRepository.findById(userId).orElseThrow(InvalidCredentialsException::new);
        if (userEntity.getStatus() != UserStatus.ACTIVE || !userEntity.isEmailVerified()
                || userEntity.getRole() == null || userEntity.getRole().getName() == null) {
            throw new InvalidCredentialsException();
        }
        return CurrentUserResponse.from(userEntity);
    }

    public LoginResponse login(LoginRequest loginRequest) {
        if (loginRequest == null) { throw new InvalidCredentialsException(); }
        String email;
        try { email = AuthInputPolicy.email(loginRequest.email()); }
        catch (InvalidAuthInputException invalid) { throw new InvalidCredentialsException(); }
        var user = userRepository.findByEmail(email);
        boolean matches = bCryptPasswordHasher.matches(loginRequest.password(),
                user.map(UserEntity::getPasswordHash).orElse(dummyHash));
        if (!matches || user.isEmpty() || user.get().getStatus() != UserStatus.ACTIVE
                || !user.get().isEmailVerified()) {
            throw new InvalidCredentialsException();
        }
        UserEntity userEntity = user.get();
        IssuedToken issuedToken = jwtService.issue(userEntity.getId());
        return new LoginResponse(issuedToken.value(), "Bearer", issuedToken.expiresInSeconds(),
                UserResponse.from(userEntity));
    }
}
