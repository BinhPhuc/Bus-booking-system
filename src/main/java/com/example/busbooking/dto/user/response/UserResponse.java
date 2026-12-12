package com.example.busbooking.dto.user.response;

import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;

public record UserResponse(Long id, String fullName, String email, String phone,
                         RoleName role, boolean emailVerified) {
    public static UserResponse from(UserEntity user) {
        return new UserResponse(user.getId(), user.getFullName(), user.getEmail(),
                user.getPhone(), user.getRole().getName(), user.isEmailVerified());
    }
}
