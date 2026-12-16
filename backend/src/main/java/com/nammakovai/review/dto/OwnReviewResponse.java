package com.nammakovai.review.dto;

import com.nammakovai.review.Review;
import com.nammakovai.review.ReviewStatus;
import java.time.Instant;

/** One of my own reviews. If it was hidden, I can see that and why. */
public record OwnReviewResponse(Long id, Long placeId, String placeName, String placeSlug, int rating,
        String title, String body, ReviewStatus status, String moderationReason, Instant createdAt) {

    public static OwnReviewResponse from(Review review) {
        return new OwnReviewResponse(review.getId(), review.getPlace().getId(), review.getPlace().getName(),
                review.getPlace().getSlug(), review.getRating(), review.getTitle(), review.getBody(),
                review.getStatus(), review.getModerationReason(), review.getCreatedAt());
    }
}
