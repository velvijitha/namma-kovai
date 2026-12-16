package com.nammakovai.auth.dto;

import com.nammakovai.common.validation.ValidEmail;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

/** The sign-up password rules are not repeated here: a wrong password is simply wrong. */
public record LoginRequest(
        @ValidEmail String email,
        @NotEmpty @Size(max = 200) String password) {

    public LoginRequest {
        email = RegisterRequest.normalizeEmail(email);
    }

    @Override
    public String toString() {
        return "LoginRequest[hidden]";
    }
}
