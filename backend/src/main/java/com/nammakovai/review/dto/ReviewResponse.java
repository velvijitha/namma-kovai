package com.nammakovai.review.dto;

import com.nammakovai.review.Review;
import java.time.Instant;

/** What everyone sees. No user ID and no e-mail address, only the display name. */
public record ReviewResponse(Long id, int rating, String title, String body, String authorName, Instant createdAt) {

    public static ReviewResponse from(Review review) {
        return new ReviewResponse(review.getId(), review.getRating(), review.getTitle(), review.getBody(),
                review.getAuthor().getDisplayName(), review.getCreatedAt());
    }
}
