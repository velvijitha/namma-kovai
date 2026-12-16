package com.nammakovai.place.dto;

import com.nammakovai.category.dto.CategoryResponse;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.place.Place;
import com.nammakovai.place.PlaceType;
import com.nammakovai.place.dto.PlaceExtras.DestinationInfo;
import com.nammakovai.place.dto.PlaceExtras.RestaurantInfo;
import java.time.LocalDate;
import java.util.List;

/**
 * Everything on the page of one place.
 *
 * @param verifiedOn   null = the details are not verified, and the page must say so
 * @param openingHours null = "Hours not verified. Check before visiting."
 */
public record PlacePage(Long id, PlaceType type, String name, String slug, String shortDescription,
        String description, CategoryResponse category, String address, String area, double latitude, double longitude,
        String phone, String websiteUrl, String source, LocalDate verifiedOn, OpeningHours openingHours,
        List<ImageResponse> images, Double averageRating, int reviewCount,
        DestinationInfo destination, RestaurantInfo restaurant) {

    public static PlacePage from(Place place) {
        return new PlacePage(place.getId(), place.getType(), place.getName(), place.getSlug(),
                place.getShortDescription(), place.getDescription(), CategoryResponse.from(place.getCategory()),
                place.getAddress(), place.getArea(), place.getLatitude(), place.getLongitude(), place.getPhone(),
                place.getWebsiteUrl(), place.getSource(), CoimbatoreTime.dateOf(place.getLastVerifiedAt()),
                OpeningHours.from(place), place.getImages().stream().map(ImageResponse::from).toList(),
                place.getAverageRating(), place.getReviewCount(),
                DestinationInfo.from(place), RestaurantInfo.from(place));
    }
}
