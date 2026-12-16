package com.nammakovai.auth;

import com.nammakovai.auth.dto.AuthResponse;
import com.nammakovai.auth.dto.ChangePasswordRequest;
import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "My account")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class PasswordController {

    private final AuthService authService;
    private final RefreshCookie cookie;

    PasswordController(AuthService authService, RefreshCookie cookie) {
        this.authService = authService;
        this.cookie = cookie;
    }

    @PutMapping("/api/v1/users/me/password")
    @Operation(summary = "Change my password and log out all other devices")
    public ResponseEntity<AuthResponse> changePassword(
            @CurrentUserId Long userId, @Valid @RequestBody ChangePasswordRequest request) {
        return cookie.respond(HttpStatus.OK, authService.changePassword(userId, request));
    }
}
