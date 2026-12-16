package com.nammakovai.review.dto;

import com.nammakovai.common.validation.Texts;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** @param reason the author can read it, so they know what was wrong */
public record HideReviewRequest(@NotNull @Size(min = 5, max = 300) String reason) {

    public HideReviewRequest {
        reason = Texts.clean(reason);
    }
}
