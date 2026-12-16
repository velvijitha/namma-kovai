package com.nammakovai.review.dto;

import com.nammakovai.review.Review;
import com.nammakovai.review.ReviewStatus;
import java.time.Instant;

/** For moderators. The audit log stores the same shape as "before" and "after". */
public record AdminReviewResponse(Long id, Long placeId, String placeName, Long authorId, String authorName,
        int rating, String title, String body, ReviewStatus status, Long moderatedBy, Instant moderatedAt,
        String moderationReason, Instant createdAt) {

    public static AdminReviewResponse from(Review review) {
        return new AdminReviewResponse(review.getId(), review.getPlace().getId(), review.getPlace().getName(),
                review.getAuthor().getId(), review.getAuthor().getDisplayName(), review.getRating(),
                review.getTitle(), review.getBody(), review.getStatus(), review.getModeratedBy(),
                review.getModeratedAt(), review.getModerationReason(), review.getCreatedAt());
    }
}
