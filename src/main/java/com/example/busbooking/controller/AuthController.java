package com.example.busbooking.controller;

import com.example.busbooking.controller.docs.AuthApi;
import com.example.busbooking.dto.auth.request.LoginRequest;
import com.example.busbooking.dto.auth.request.RegisterRequest;
import com.example.busbooking.dto.auth.request.ResendVerificationRequest;
import com.example.busbooking.dto.auth.request.VerifyEmailRequest;
import com.example.busbooking.dto.auth.response.CurrentUserResponse;
import com.example.busbooking.dto.auth.response.LoginResponse;
import com.example.busbooking.dto.auth.response.MessageResponse;
import com.example.busbooking.dto.user.response.UserResponse;
import com.example.busbooking.security.AuthenticatedPrincipal;
import com.example.busbooking.service.AuthService;
import com.example.busbooking.service.EmailVerificationService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController implements AuthApi {
    private final AuthService authService;
    private final EmailVerificationService emailVerificationService;

    @Override
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest registerRequest) {
        return ResponseEntity.status(HttpStatus.CREATED).cacheControl(CacheControl.noStore())
                .body(authService.register(registerRequest));
    }

    @Override
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest loginRequest) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(authService.login(loginRequest));
    }

    @Override
    @PostMapping("/verify-email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public ResponseEntity<Void> verify(@Valid @RequestBody VerifyEmailRequest verifyEmailRequest) {
        emailVerificationService.verify(verifyEmailRequest);
        return ResponseEntity.noContent().cacheControl(CacheControl.noStore()).build();
    }

    @Override
    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public ResponseEntity<MessageResponse> resend(
            @Valid @RequestBody ResendVerificationRequest resendVerificationRequest) {
        emailVerificationService.resend(resendVerificationRequest.email());
        return ResponseEntity.accepted().cacheControl(CacheControl.noStore())
                .body(new MessageResponse("If the account is eligible, a verification email has been sent"));
    }

    @Override
    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    public ResponseEntity<CurrentUserResponse> me(
            @AuthenticationPrincipal AuthenticatedPrincipal authenticatedPrincipal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(authService.currentUser(authenticatedPrincipal.userId()));
    }
}
