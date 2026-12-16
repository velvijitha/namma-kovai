package com.nammakovai.place.dto;

import com.nammakovai.category.dto.CategoryResponse;
import com.nammakovai.place.Place;
import com.nammakovai.place.PlaceType;
import com.nammakovai.place.dto.PlaceExtras.DestinationInfo;
import com.nammakovai.place.dto.PlaceExtras.RestaurantInfo;

/** The short version for list pages: only what a card shows. */
public record PlaceCard(Long id, PlaceType type, String name, String slug, String shortDescription,
        CategoryResponse category, String area, double latitude, double longitude, ImageResponse coverImage,
        Double averageRating, int reviewCount, boolean verified,
        DestinationInfo destination, RestaurantInfo restaurant) {

    public static PlaceCard from(Place place) {
        return new PlaceCard(place.getId(), place.getType(), place.getName(), place.getSlug(),
                place.getShortDescription(), CategoryResponse.from(place.getCategory()), place.getArea(),
                place.getLatitude(), place.getLongitude(),
                place.getCoverImage().map(ImageResponse::from).orElse(null),
                place.getAverageRating(), place.getReviewCount(), place.isVerified(),
                DestinationInfo.from(place), RestaurantInfo.from(place));
    }
}
