package com.nammakovai.event.dto;

import com.nammakovai.place.Place;
import com.nammakovai.place.PlaceStatus;

/** A link to a place page. Null when the place is not public, so the link never leads to "not found". */
public record PlaceRef(String slug, String name) {

    public static PlaceRef from(Place place) {
        return place == null || place.getStatus() != PlaceStatus.ACTIVE ? null
                : new PlaceRef(place.getSlug(), place.getName());
    }
}
