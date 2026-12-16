package com.nammakovai.auth.dto;

import com.nammakovai.common.validation.ValidPassword;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotEmpty @Size(max = 200) String currentPassword,
        @ValidPassword String newPassword) {

    /** Records print all their values by default. Passwords must never reach a log file. */
    @Override
    public String toString() {
        return "ChangePasswordRequest[hidden]";
    }
}
