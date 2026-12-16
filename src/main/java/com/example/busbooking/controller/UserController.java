package com.example.busbooking.controller;

import com.example.busbooking.controller.docs.UserApi;
import com.example.busbooking.dto.user.request.UpdateProfileRequest;
import com.example.busbooking.dto.user.response.UserResponse;
import com.example.busbooking.security.AuthenticatedPrincipal;
import com.example.busbooking.service.UserService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users/me")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
public class UserController implements UserApi {
    private final UserService userService;

    @Override
    @GetMapping
    public ResponseEntity<UserResponse> profile(
            @AuthenticationPrincipal AuthenticatedPrincipal authenticatedPrincipal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(userService.getProfile(authenticatedPrincipal.userId()));
    }

    @Override
    @PutMapping
    public ResponseEntity<UserResponse> update(@AuthenticationPrincipal AuthenticatedPrincipal authenticatedPrincipal,
                                               @Valid @RequestBody UpdateProfileRequest updateProfileRequest) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(userService.updateProfile(authenticatedPrincipal.userId(), updateProfileRequest));
    }
}
