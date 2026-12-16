package com.nammakovai.auth;

import com.nammakovai.auth.dto.AuthResponse;
import com.nammakovai.security.AppSecurityProperties;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

/** Builds the cookie that carries the refresh token. */
@Component
class RefreshCookie {

    static final String NAME = "refresh_token";

    private final AppSecurityProperties properties;

    RefreshCookie(AppSecurityProperties properties) {
        this.properties = properties;
    }

    /** The session's JSON as the response body, and its refresh token as a cookie. */
    ResponseEntity<AuthResponse> respond(HttpStatus status, Session session) {
        ResponseCookie cookie = build(session.refreshToken(), properties.refreshTokenTtl());
        return ResponseEntity.status(status).header(HttpHeaders.SET_COOKIE, cookie.toString()).body(session.body());
    }

    /** An empty response that tells the browser to delete the cookie. */
    ResponseEntity<Void> respondLoggedOut() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, build("", Duration.ZERO).toString()).build();
    }

    private ResponseCookie build(String value, Duration maxAge) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)                     // JavaScript cannot read it
                .secure(properties.secureCookie())  // sent over HTTPS only
                .sameSite("Strict")                 // never sent by other websites
                .path("/api/v1/auth")               // sent only where it is needed
                .maxAge(maxAge)
                .build();
    }
}
