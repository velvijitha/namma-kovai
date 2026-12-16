package com.nammakovai.place.dto;

import com.nammakovai.common.validation.Texts;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * @param slug    the web address part; empty = made from the name
 * @param version the version you opened for editing (not needed when creating)
 */
public record DestinationRequest(
        @Size(max = 140) @Pattern(regexp = SLUG, message = SLUG_MESSAGE) String slug,
        @NotNull @Valid PlaceDetails details,
        @NotNull Boolean hiddenGem,
        @Size(max = 200) String entryFeeNote,
        Integer version) {

    static final String SLUG = "[a-z0-9]+(-[a-z0-9]+)*";
    static final String SLUG_MESSAGE = "may only have small letters, digits and single dashes";

    public DestinationRequest {
        slug = Texts.clean(slug);
        entryFeeNote = Texts.clean(entryFeeNote);
    }
}
