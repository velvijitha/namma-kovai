package com.nammakovai.place.dto;

import com.nammakovai.place.Place;
import com.nammakovai.place.PlaceStatus;
import com.nammakovai.place.PlaceType;
import com.nammakovai.place.dto.PlaceExtras.DestinationInfo;
import com.nammakovai.place.dto.PlaceExtras.RestaurantInfo;

/** What the admin form needs. The audit log stores the same shape as "before" and "after". */
public record AdminPlaceResponse(Long id, PlaceType type, PlaceStatus status, int version, String slug,
        PlaceDetails details, DestinationInfo destination, RestaurantInfo restaurant, OpeningHours openingHours) {

    public static AdminPlaceResponse from(Place place) {
        return new AdminPlaceResponse(place.getId(), place.getType(), place.getStatus(), place.getVersion(),
                place.getSlug(), PlaceDetails.from(place), DestinationInfo.from(place), RestaurantInfo.from(place),
                OpeningHours.from(place));
    }
}
