package com.example.busbooking.service;

import com.example.busbooking.dto.user.request.UpdateProfileRequest;
import com.example.busbooking.dto.user.response.UserResponse;
import com.example.busbooking.enums.UserStatus;
import com.example.busbooking.exception.InvalidAuthInputException;
import com.example.busbooking.exception.InvalidCredentialsException;
import com.example.busbooking.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository userRepository;

    public UserResponse getProfile(Long userId) {
        if (userId == null || userId <= 0) { throw new InvalidCredentialsException(); }
        var userEntity = userRepository.findById(userId).orElseThrow(InvalidCredentialsException::new);
        if (userEntity.getStatus() != UserStatus.ACTIVE || !userEntity.isEmailVerified()
                || userEntity.getRole() == null || userEntity.getRole().getName() == null) {
            throw new InvalidCredentialsException();
        }
        return UserResponse.from(userEntity);
    }

    @Transactional
    public UserResponse updateProfile(Long userId, UpdateProfileRequest updateProfileRequest) {
        if (updateProfileRequest == null) {
            throw new InvalidAuthInputException("request", "Profile data is required");
        }
        String name = AuthInputPolicy.fullName(updateProfileRequest.fullName());
        String phone = AuthInputPolicy.phone(updateProfileRequest.phone());
        if (userId == null || userId <= 0
                || userRepository.updateProfile(userId, name, phone, UserStatus.ACTIVE) != 1) {
            throw new InvalidCredentialsException();
        }
        return getProfile(userId);
    }
}
