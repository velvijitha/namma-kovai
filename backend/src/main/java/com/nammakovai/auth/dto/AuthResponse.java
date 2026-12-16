package com.nammakovai.auth.dto;

import com.nammakovai.user.dto.UserResponse;

/**
 * Sent after sign-up, login and refresh. The refresh token is NOT in here: it goes
 * into an HttpOnly cookie, where JavaScript cannot read it.
 */
public record AuthResponse(String accessToken, long expiresInSeconds, UserResponse user) {
}
