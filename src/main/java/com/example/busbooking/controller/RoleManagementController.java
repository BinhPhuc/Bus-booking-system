package com.example.busbooking.controller;

import com.example.busbooking.controller.docs.RoleManagementApi;
import com.example.busbooking.dto.user.request.ChangeRoleRequest;
import com.example.busbooking.dto.user.response.UserResponse;
import com.example.busbooking.enums.RoleName;
import com.example.busbooking.security.AuthenticatedPrincipal;
import com.example.busbooking.service.RoleManagementService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class RoleManagementController implements RoleManagementApi {
    private final RoleManagementService roleManagementService;

    @Override
    @PutMapping("/api/admin/users/{userId}/role")
    public ResponseEntity<UserResponse> changeRole(
            @AuthenticationPrincipal AuthenticatedPrincipal authenticatedPrincipal,
            @PathVariable Long userId, @Valid @RequestBody ChangeRoleRequest changeRoleRequest) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(roleManagementService.changeRole(authenticatedPrincipal.userId(), userId,
                        RoleName.valueOf(changeRoleRequest.role().name())));
    }
}
