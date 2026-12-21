package com.nammakovai.place.dto;

import com.nammakovai.area.dto.AreaRef;
import com.nammakovai.category.dto.CategoryResponse;
import com.nammakovai.place.Closure;
import com.nammakovai.place.Place;
import com.nammakovai.place.PlaceType;
import com.nammakovai.place.Scope;
import com.nammakovai.place.VerificationStatus;
import com.nammakovai.place.dto.PlaceExtras.DestinationInfo;
import com.nammakovai.place.dto.PlaceExtras.RestaurantInfo;

/**
 * The short version for list pages: only what a card shows.
 *
 * @param latitude null together with longitude = no checked map pin yet
 * @param locality the area page, or null
 */
public record PlaceCard(Long id, PlaceType type, String name, String slug, String shortDescription,
        CategoryResponse category, String area, AreaRef locality, Scope scope, Double latitude, Double longitude,
        ImageResponse coverImage, Double averageRating, int reviewCount, VerificationStatus verification,
        Closure closure, DestinationInfo destination, RestaurantInfo restaurant) {

    public static PlaceCard from(Place place) {
        return new PlaceCard(place.getId(), place.getType(), place.getName(), place.getSlug(),
                place.getShortDescription(), CategoryResponse.from(place.getCategory()), place.getArea(),
                AreaRef.from(place.getLocality()), place.getScope(), place.getLatitude(), place.getLongitude(),
                place.getCoverImage().map(ImageResponse::from).orElse(null),
                place.getAverageRating(), place.getReviewCount(), place.getVerificationStatus(), place.getClosure(),
                DestinationInfo.from(place), RestaurantInfo.from(place));
    }
}
