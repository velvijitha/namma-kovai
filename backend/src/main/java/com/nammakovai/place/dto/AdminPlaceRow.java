package com.nammakovai.place.dto;

import com.nammakovai.place.Place;
import com.nammakovai.place.PlaceStatus;
import com.nammakovai.place.PlaceType;
import com.nammakovai.place.VerificationStatus;
import java.time.Instant;

/** One line of the admin table. */
public record AdminPlaceRow(Long id, PlaceType type, PlaceStatus status, String name, String slug,
        String categoryName, String area, VerificationStatus verification, int reviewCount, Instant createdAt) {

    public static AdminPlaceRow from(Place place) {
        return new AdminPlaceRow(place.getId(), place.getType(), place.getStatus(), place.getName(), place.getSlug(),
                place.getCategory().getName(), place.getArea(), place.getVerificationStatus(), place.getReviewCount(),
                place.getCreatedAt());
    }
}
