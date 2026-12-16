package com.example.busbooking.controller.docs;

import com.example.busbooking.dto.common.ErrorResponse;
import com.example.busbooking.dto.user.request.UpdateProfileRequest;
import com.example.busbooking.dto.user.response.UserResponse;
import com.example.busbooking.security.AuthenticatedPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.*;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "User profile")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "Invalid profile fields", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "401", description = "Authentication required", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "500", description = "Internal error", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
})
public interface UserApi {

    @Operation(summary = "Read your own profile")
    ResponseEntity<UserResponse> profile(AuthenticatedPrincipal authenticatedPrincipal);

    @Operation(summary = "Replace your full name and Vietnamese contact phone")
    ResponseEntity<UserResponse> update(AuthenticatedPrincipal authenticatedPrincipal,
                                        UpdateProfileRequest updateProfileRequest);
}
