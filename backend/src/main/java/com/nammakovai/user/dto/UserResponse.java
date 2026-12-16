package com.nammakovai.user.dto;

import com.nammakovai.user.RoleName;
import com.nammakovai.user.User;
import java.time.Instant;
import java.util.List;

/** What the owner of an account may see about it. There is no password hash here. */
public record UserResponse(Long id, String email, String displayName, List<RoleName> roles, Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getDisplayName(),
                user.getRoleNames(), user.getCreatedAt());
    }
}
