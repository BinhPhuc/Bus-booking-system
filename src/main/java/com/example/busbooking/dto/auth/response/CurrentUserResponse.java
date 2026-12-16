package com.example.busbooking.dto.auth.response;

import com.example.busbooking.entity.UserEntity;
import com.example.busbooking.enums.RoleName;

public record CurrentUserResponse(Long id, String fullName, String email, String phone,
                         RoleName role, boolean emailVerified) {
    public static CurrentUserResponse from(UserEntity userEntity) {
        return new CurrentUserResponse(userEntity.getId(), userEntity.getFullName(), userEntity.getEmail(),
                userEntity.getPhone(), userEntity.getRole().getName(), userEntity.isEmailVerified());
    }
}
