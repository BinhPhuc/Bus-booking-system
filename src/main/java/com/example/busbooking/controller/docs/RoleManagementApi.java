package com.example.busbooking.controller.docs;

import com.example.busbooking.dto.common.ErrorResponse;
import com.example.busbooking.dto.user.request.ChangeRoleRequest;
import com.example.busbooking.dto.user.response.UserResponse;
import com.example.busbooking.security.AuthenticatedPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.*;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Super admin role management")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "Only USER/ADMIN may be assigned", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "403", description = "Only SUPER_ADMIN may manage roles; the root role is immutable", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "404", description = "Target user not found", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "409", description = "Promotion requires active verified target", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
})
public interface RoleManagementApi {

    @Operation(summary = "SUPER_ADMIN only: assign USER or ADMIN; never change the super admin")
    ResponseEntity<UserResponse> changeRole(AuthenticatedPrincipal authenticatedPrincipal,
                                            Long userId, ChangeRoleRequest changeRoleRequest);
}
