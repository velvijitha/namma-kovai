package com.nammakovai.review;

import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.review.dto.OwnReviewResponse;
import com.nammakovai.review.dto.ReviewRequest;
import com.nammakovai.review.dto.ReviewResponse;
import com.nammakovai.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Reviews")
public class ReviewController {

    private final ReviewService reviewService;

    public ReviewController(ReviewService reviewService) {
        this.reviewService = reviewService;
    }

    @GetMapping("/places/{placeId}/reviews")
    @Operation(summary = "List the reviews of a place, newest first")
    public PageResponse<ReviewResponse> list(@PathVariable Long placeId, @Valid @ParameterObject PageParams page) {
        return reviewService.listForPlace(placeId, page);
    }

    @PostMapping("/places/{placeId}/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Review a place (once per user)")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public OwnReviewResponse create(@CurrentUserId Long userId, @PathVariable Long placeId,
            @Valid @RequestBody ReviewRequest request) {
        return reviewService.create(userId, placeId, request);
    }

    @PutMapping("/reviews/{id}")
    @Operation(summary = "Edit my review")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public OwnReviewResponse update(@CurrentUserId Long userId, @PathVariable Long id,
            @Valid @RequestBody ReviewRequest request) {
        return reviewService.update(userId, id, request);
    }

    @DeleteMapping("/reviews/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete my review")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public void delete(@CurrentUserId Long userId, @PathVariable Long id) {
        reviewService.delete(userId, id);
    }

    @GetMapping("/users/me/reviews")
    @Operation(summary = "List my reviews, optionally only the one for a certain place")
    @SecurityRequirement(name = OpenApiConfig.BEARER)
    public PageResponse<OwnReviewResponse> listOwn(@CurrentUserId Long userId,
            @RequestParam(required = false) Long placeId, @Valid @ParameterObject PageParams page) {
        return reviewService.listOwn(userId, placeId, page);
    }
}
