package com.nammakovai.place.dto;

import static com.nammakovai.common.validation.Texts.clean;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * What we must know about a photo before we may show it.
 *
 * @param altText   describes the photo for people who cannot see it
 * @param credit    who took it
 * @param license   e.g. "Own photo" or "CC BY-SA 4.0"
 * @param sourceUrl the page it came from, if it is not our own
 * @param sortOrder smaller numbers come first in the gallery
 */
public record ImageDetails(
        @NotNull @Size(min = 5, max = 250) String altText,
        @NotNull @Size(min = 2, max = 150) String credit,
        @NotNull @Size(min = 2, max = 60) String license,
        @Size(max = 500) @Pattern(regexp = "https?://\\S+", message = "must start with http:// or https://")
        String sourceUrl,
        @Min(0) @Max(1000) Integer sortOrder) {

    public ImageDetails {
        altText = clean(altText);
        credit = clean(credit);
        license = clean(license);
        sourceUrl = clean(sourceUrl);
        sortOrder = sortOrder == null ? 0 : sortOrder;
    }
}
