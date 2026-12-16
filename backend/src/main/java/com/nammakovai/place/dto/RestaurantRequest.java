package com.nammakovai.place.dto;

import com.nammakovai.common.validation.Texts;
import com.nammakovai.place.VegType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

/** priceLevel and vegType may be empty, which means "not known". */
public record RestaurantRequest(
        @Size(max = 140)
        @Pattern(regexp = DestinationRequest.SLUG, message = DestinationRequest.SLUG_MESSAGE) String slug,
        @NotNull @Valid PlaceDetails details,
        @Min(1) @Max(4) Integer priceLevel,
        VegType vegType,
        @NotNull @Size(max = 10) Set<@NotNull Long> cuisineIds,
        Integer version) {

    public RestaurantRequest {
        slug = Texts.clean(slug);
    }
}
