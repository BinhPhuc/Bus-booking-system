package com.example.busbooking.dto.user.response;

import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;

public record UserResponse(Long id, String fullName, String email, String phone,
                         RoleName role, boolean emailVerified) {
    public static UserResponse from(UserEntity userEntity) {
        return new UserResponse(userEntity.getId(), userEntity.getFullName(), userEntity.getEmail(),
                userEntity.getPhone(), userEntity.getRole().getName(), userEntity.isEmailVerified());
    }
}
