package com.nammakovai.user;

import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.security.CurrentUserId;
import com.nammakovai.user.dto.UpdateProfileRequest;
import com.nammakovai.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** "/me" instead of "/users/7": there is no ID to change, so nobody can open another profile. */
@RestController
@RequestMapping("/api/v1/users/me")
@Tag(name = "My account")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "Show my profile")
    public UserResponse getProfile(@CurrentUserId Long userId) {
        return userService.getProfile(userId);
    }

    @PatchMapping
    @Operation(summary = "Change my display name")
    public UserResponse updateProfile(@CurrentUserId Long userId, @Valid @RequestBody UpdateProfileRequest request) {
        return userService.rename(userId, request.displayName());
    }
}
