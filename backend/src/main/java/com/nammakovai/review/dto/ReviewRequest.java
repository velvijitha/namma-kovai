package com.nammakovai.review.dto;

import static com.nammakovai.common.validation.Texts.clean;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Only the stars are required. */
public record ReviewRequest(
        @NotNull @Min(1) @Max(5) Integer rating,
        @Size(max = 100) String title,
        @Size(max = 2000) String body) {

    public ReviewRequest {
        title = clean(title);
        body = clean(body);
    }
}
