package com.example.busbooking.service;

import com.example.busbooking.business.port.repository.RoleRepository;
import com.example.busbooking.business.port.repository.UserRepository;
import com.example.busbooking.business.port.security.PasswordHasher;
import com.example.busbooking.business.port.security.TokenProvider;
import com.example.busbooking.domain.model.User;
import com.example.busbooking.dto.auth.request.LoginRequest;
import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.dto.auth.response.CurrentUserResponse;
import com.example.busbooking.dto.auth.response.LoginResponse;
import com.example.busbooking.dto.user.response.UserResponse;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.DuplicateEmailException;
import com.example.busbooking.exception.InvalidAuthInputException;
import com.example.busbooking.exception.InvalidCredentialsException;
import com.example.busbooking.security.IssuedToken;
import org.springframework.stereotype.Service;

@Service
public class AuthService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordHasher passwords;
    private final TokenProvider tokens;
    private final EmailVerificationService verification;
    private final String dummyHash;

    public AuthService(UserRepository users, RoleRepository roles, PasswordHasher passwords,
                       TokenProvider tokens, EmailVerificationService verification) {
        this.users = users;
        this.roles = roles;
        this.passwords = passwords;
        this.tokens = tokens;
        this.verification = verification;
        this.dummyHash = passwords.hash("dummy-password-comparison-only");
    }

    public UserResponse register(RegisterRequest request) {
        if (request == null) { throw new InvalidAuthInputException("request", "Registration data is required"); }
        String email = AuthInputPolicy.email(request.email());
        String name = AuthInputPolicy.fullName(request.fullName());
        String phone = AuthInputPolicy.phone(request.phone());
        AuthInputPolicy.registrationPassword(request.password());
        if (users.existsByEmail(email)) { throw new DuplicateEmailException(); }
        var role = roles.findByName(RoleName.USER)
                .orElseThrow(() -> new IllegalStateException("Required USER role is missing"));
        User pending = new User(null, name, email, passwords.hash(request.password()), phone,
                role, UserStatus.ACTIVE, false, null, null);
        return UserResponse.from(verification.register(pending));
    }

    public CurrentUserResponse currentUser(Long userId) {
        if (userId == null || userId <= 0) { throw new InvalidCredentialsException(); }
        User user = users.findById(userId).orElseThrow(InvalidCredentialsException::new);
        if (user.getStatus() != UserStatus.ACTIVE || !user.isEmailVerified()
                || user.getRole() == null || user.getRole().getName() == null) {
            throw new InvalidCredentialsException();
        }
        return CurrentUserResponse.from(user);
    }

    public LoginResponse login(LoginRequest request) {
        if (request == null) { throw new InvalidCredentialsException(); }
        String email;
        try { email = AuthInputPolicy.email(request.email()); }
        catch (InvalidAuthInputException invalid) { throw new InvalidCredentialsException(); }
        var user = users.findByEmail(email);
        boolean matches = passwords.matches(request.password(), user.map(User::getPasswordHash).orElse(dummyHash));
        if (!matches || user.isEmpty() || user.get().getStatus() != UserStatus.ACTIVE
                || !user.get().isEmailVerified()) {
            throw new InvalidCredentialsException();
        }
        User authenticated = user.get();
        IssuedToken token = tokens.issue(authenticated.getId());
        return new LoginResponse(token.value(), "Bearer", token.expiresInSeconds(), UserResponse.from(authenticated));
    }
}
