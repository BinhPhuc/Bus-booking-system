package com.example.busbooking.controller.docs;

import com.example.busbooking.dto.auth.request.LoginRequest;
import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.dto.auth.request.ResendVerificationRequest;
import com.example.busbooking.dto.auth.request.VerifyEmailRequest;
import com.example.busbooking.dto.auth.response.CurrentUserResponse;
import com.example.busbooking.dto.auth.response.LoginResponse;
import com.example.busbooking.dto.auth.response.MessageResponse;
import com.example.busbooking.dto.common.ErrorResponse;
import com.example.busbooking.dto.user.response.UserResponse;
import com.example.busbooking.security.AuthenticatedPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.*;
import io.swagger.v3.oas.annotations.media.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

@Tag(name = "Authentication", description = "Email OTP registration and JWT access")
@ApiResponses({
        @ApiResponse(responseCode = "400", description = "Invalid request or verification code", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "401", description = "Authentication failed", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "429", description = "Request limit or resend cooldown", content = @Content(schema = @Schema(implementation = ErrorResponse.class))),
        @ApiResponse(responseCode = "500", description = "Internal error", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
})
public interface AuthApi {

    @ApiResponse(responseCode = "409", description = "Email already registered", content = @Content(schema = @Schema(implementation = ErrorResponse.class)))
    @Operation(summary = "Register a USER and queue an email verification code")
    ResponseEntity<UserResponse> register(RegisterRequest registerRequest);

    @Operation(summary = "Login after email verification and receive an access JWT")
    ResponseEntity<LoginResponse> login(LoginRequest loginRequest);

    @Operation(summary = "Verify a six-digit email code; does not issue a JWT")
    ResponseEntity<Void> verify(VerifyEmailRequest verifyEmailRequest);

    @Operation(summary = "Request another code if the account is eligible")
    ResponseEntity<MessageResponse> resend(ResendVerificationRequest resendVerificationRequest);

    @Operation(summary = "Read the current authenticated account")
    ResponseEntity<CurrentUserResponse> me(AuthenticatedPrincipal authenticatedPrincipal);
}
