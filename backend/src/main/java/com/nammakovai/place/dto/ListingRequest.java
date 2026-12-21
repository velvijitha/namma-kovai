package com.nammakovai.place.dto;

import com.nammakovai.common.validation.Texts;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A hotel, college, hospital, cinema, sports venue, transport hub or service.
 *
 * @param slug    the web address part; empty = made from the name
 * @param version the version you opened for editing (not needed when creating)
 */
public record ListingRequest(
        @Size(max = 140)
        @Pattern(regexp = DestinationRequest.SLUG, message = DestinationRequest.SLUG_MESSAGE) String slug,
        @NotNull @Valid PlaceDetails details,
        Integer version) {

    public ListingRequest {
        slug = Texts.clean(slug);
    }
}
