package com.example.busbooking.dto.auth.response;

import com.example.busbooking.domain.model.User;
import com.example.busbooking.enums.RoleName;

public record CurrentUserResponse(Long id, String fullName, String email, String phone,
                         RoleName role, boolean emailVerified) {
    public static CurrentUserResponse from(User user) {
        return new CurrentUserResponse(user.getId(), user.getFullName(), user.getEmail(),
                user.getPhone(), user.getRole().getName(), user.isEmailVerified());
    }
}
