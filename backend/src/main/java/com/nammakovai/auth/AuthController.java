package com.nammakovai.auth;

import com.nammakovai.auth.dto.AuthResponse;
import com.nammakovai.auth.dto.LoginRequest;
import com.nammakovai.auth.dto.RegisterRequest;
import com.nammakovai.common.exception.UnauthorizedException;
import com.nammakovai.security.ClientAddress;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication")
public class AuthController {

    private final AuthService authService;
    private final SessionService sessions;
    private final RefreshCookie cookie;

    AuthController(AuthService authService, SessionService sessions, RefreshCookie cookie) {
        this.authService = authService;
        this.sessions = sessions;
        this.cookie = cookie;
    }

    @PostMapping("/register")
    @Operation(summary = "Create a citizen account and log in")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest http) {
        return cookie.respond(HttpStatus.CREATED, authService.register(request, ClientAddress.of(http)));
    }

    @PostMapping("/login")
    @Operation(summary = "Log in with e-mail and password")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        return cookie.respond(HttpStatus.OK, authService.login(request, ClientAddress.of(http)));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Get a new access token, using the refresh cookie")
    public ResponseEntity<AuthResponse> refresh(
            @Parameter(hidden = true) @CookieValue(name = RefreshCookie.NAME, required = false) String refreshToken) {
        if (refreshToken == null) {
            throw new UnauthorizedException("You are not logged in.");
        }
        return cookie.respond(HttpStatus.OK, sessions.refresh(refreshToken));
    }

    @PostMapping("/logout")
    @Operation(summary = "Log out this browser")
    public ResponseEntity<Void> logout(
            @Parameter(hidden = true) @CookieValue(name = RefreshCookie.NAME, required = false) String refreshToken) {
        if (refreshToken != null) {
            sessions.close(refreshToken);
        }
        return cookie.respondLoggedOut();
    }
}
