package com.nammakovai.place.dto;

import com.nammakovai.place.Place;
import com.nammakovai.place.PlaceStatus;
import com.nammakovai.place.PlaceType;
import java.time.Instant;

/** One line of the admin table. */
public record AdminPlaceRow(Long id, PlaceType type, PlaceStatus status, String name, String slug,
        String categoryName, boolean verified, int reviewCount, Instant createdAt) {

    public static AdminPlaceRow from(Place place) {
        return new AdminPlaceRow(place.getId(), place.getType(), place.getStatus(), place.getName(), place.getSlug(),
                place.getCategory().getName(), place.isVerified(), place.getReviewCount(), place.getCreatedAt());
    }
}
