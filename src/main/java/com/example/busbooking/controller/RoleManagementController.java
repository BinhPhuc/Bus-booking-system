package com.example.busbooking.controller;

import com.example.busbooking.controller.docs.RoleManagementApi;
import com.example.busbooking.dto.user.request.ChangeRoleRequest;
import com.example.busbooking.dto.user.response.UserResponse;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.security.AuthenticatedPrincipal;
import com.example.busbooking.service.RoleManagementService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@SecurityRequirement(name = "bearerAuth")
public class RoleManagementController implements RoleManagementApi {
    private final RoleManagementService roles;

    public RoleManagementController(RoleManagementService roles) {
        this.roles = roles;
    }

    @Override
    @PutMapping("/api/admin/users/{userId}/role")
    public ResponseEntity<UserResponse> changeRole(@AuthenticationPrincipal AuthenticatedPrincipal principal,
            @PathVariable Long userId, @Valid @RequestBody ChangeRoleRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(roles.changeRole(principal.userId(), userId, RoleName.valueOf(request.role().name())));
    }
}
