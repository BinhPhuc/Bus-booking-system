package com.example.busbooking.service;

import com.example.busbooking.business.port.repository.UserRepository;
import com.example.busbooking.dto.user.request.UpdateProfileRequest;
import com.example.busbooking.dto.user.response.UserResponse;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.InvalidAuthInputException;
import com.example.busbooking.exception.InvalidCredentialsException;
import org.springframework.stereotype.Service;

@Service
public class UserService {
    private final UserRepository users;

    public UserService(UserRepository users) { this.users = users; }

    public UserResponse getProfile(Long userId) {
        if (userId == null || userId <= 0) { throw new InvalidCredentialsException(); }
        var user = users.findById(userId).orElseThrow(InvalidCredentialsException::new);
        if (user.getStatus() != UserStatus.ACTIVE || !user.isEmailVerified()
                || user.getRole() == null || user.getRole().getName() == null) {
            throw new InvalidCredentialsException();
        }
        return UserResponse.from(user);
    }

    public UserResponse updateProfile(Long userId, UpdateProfileRequest request) {
        if (request == null) { throw new InvalidAuthInputException("request", "Profile data is required"); }
        String name = AuthInputPolicy.fullName(request.fullName());
        String phone = AuthInputPolicy.phone(request.phone());
        getProfile(userId);
        return users.updateProfile(userId, name, phone).map(UserResponse::from)
                .orElseThrow(InvalidCredentialsException::new);
    }
}
