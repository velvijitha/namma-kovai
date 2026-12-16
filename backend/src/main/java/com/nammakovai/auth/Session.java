package com.nammakovai.auth;

import com.nammakovai.auth.dto.AuthResponse;

/** The result of a login: the JSON body, plus the refresh token that goes into the cookie. */
record Session(AuthResponse body, String refreshToken) {

    @Override
    public String toString() {
        return "Session[hidden]";
    }
}
