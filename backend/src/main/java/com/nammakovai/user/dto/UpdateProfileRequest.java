package com.nammakovai.user.dto;

/** Only the display name can be edited. Extra fields in the JSON, such as "roles", are ignored. */
public record UpdateProfileRequest(@DisplayName String displayName) {

    public UpdateProfileRequest {
        displayName = displayName == null ? null : displayName.strip();
    }
}
