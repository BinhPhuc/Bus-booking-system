package com.example.busbooking.business.port.repository;

import com.example.busbooking.domain.model.User;
import com.example.busbooking.enums.RoleName;

public interface RoleManagementRepository {
    User changeRole(Long actorId, Long targetId, RoleName role);
}
