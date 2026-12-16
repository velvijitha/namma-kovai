package com.nammakovai.review;

import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.review.dto.AdminReviewResponse;
import com.nammakovai.review.dto.HideReviewRequest;
import com.nammakovai.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/reviews")
@Tag(name = "Admin: reviews")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class ModerationController {

    private final ModerationService moderationService;

    public ModerationController(ModerationService moderationService) {
        this.moderationService = moderationService;
    }

    @GetMapping
    @Operation(summary = "List all reviews, newest first")
    public PageResponse<AdminReviewResponse> list(
            @RequestParam(required = false) ReviewStatus status, @Valid @ParameterObject PageParams page) {
        return moderationService.list(status, page);
    }

    @PostMapping("/{id}/hide")
    @Operation(summary = "Hide a review and say why")
    public AdminReviewResponse hide(@CurrentUserId Long adminId, @PathVariable Long id,
            @Valid @RequestBody HideReviewRequest request) {
        return moderationService.hide(adminId, id, request.reason());
    }

    @PostMapping("/{id}/unhide")
    @Operation(summary = "Show a hidden review again")
    public AdminReviewResponse unhide(@PathVariable Long id) {
        return moderationService.unhide(id);
    }
}
