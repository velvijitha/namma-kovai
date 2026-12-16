package com.nammakovai.auth.dto;

import com.nammakovai.common.validation.ValidEmail;
import com.nammakovai.common.validation.ValidPassword;
import com.nammakovai.user.dto.DisplayName;
import java.util.Locale;

/** There is no "roles" field, so nobody can sign up as an administrator. */
public record RegisterRequest(
        @ValidEmail String email,
        @ValidPassword String password,
        @DisplayName String displayName) {

    /** Runs before validation: " Asha@X.com " and "asha@x.com" are the same account. */
    public RegisterRequest {
        email = normalizeEmail(email);
        displayName = displayName == null ? null : displayName.strip();
    }

    static String normalizeEmail(String email) {
        return email == null ? null : email.strip().toLowerCase(Locale.ROOT);
    }

    /** Records print all their values by default. Passwords must never reach a log file. */
    @Override
    public String toString() {
        return "RegisterRequest[hidden]";
    }
}
