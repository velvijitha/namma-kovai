package com.nammakovai.submission.dto;

import static com.nammakovai.common.validation.Texts.clean;

import com.nammakovai.submission.SubmissionType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A correction (PLACE_CORRECTION with placeSlug, EVENT_CORRECTION with eventSlug) or a new
 * listing (NEW_LISTING or NEW_EVENT with name and categoryId).
 *
 * @param message     what is wrong or missing, in your own words
 * @param evidenceUrl where we can check it: an official website, a map pin or an organiser page
 */
public record SubmissionRequest(
        @NotNull SubmissionType type,
        @Size(max = 140) String placeSlug,
        @Size(max = 170) String eventSlug,
        @Size(max = 150) String name,
        Long categoryId,
        @Size(max = 80) String area,
        @NotNull @Size(min = 10, max = 1000) String message,
        @NotNull @Size(max = 500) @Pattern(regexp = "https?://\\S+", message = "must start with http:// or https://")
        String evidenceUrl) {

    public SubmissionRequest {
        placeSlug = clean(placeSlug);
        eventSlug = clean(eventSlug);
        name = clean(name);
        area = clean(area);
        message = clean(message);
        evidenceUrl = clean(evidenceUrl);
    }
}
