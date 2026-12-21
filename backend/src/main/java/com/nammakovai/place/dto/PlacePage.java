package com.nammakovai.place.dto;

import com.nammakovai.area.dto.AreaRef;
import com.nammakovai.category.dto.CategoryResponse;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.place.Closure;
import com.nammakovai.place.Place;
import com.nammakovai.place.PlaceType;
import com.nammakovai.place.Scope;
import com.nammakovai.place.VerificationStatus;
import com.nammakovai.place.dto.PlaceExtras.DestinationInfo;
import com.nammakovai.place.dto.PlaceExtras.RestaurantInfo;
import java.time.LocalDate;
import java.util.List;

/**
 * Everything on the page of one place.
 *
 * @param latitude     null together with longitude = no checked map pin; show a map search
 * @param verification how sure we are; the page must say so plainly
 * @param verifiedOn   the day of the check or platform sighting; null when it needs verification
 * @param openingHours null = "Hours not verified. Check before visiting."
 */
public record PlacePage(Long id, PlaceType type, String name, String slug, String shortDescription,
        String description, CategoryResponse category, String address, String area, AreaRef locality, Scope scope,
        Double latitude, Double longitude, String phone, String websiteUrl, String source,
        VerificationStatus verification, LocalDate verifiedOn, Closure closure, OpeningHours openingHours,
        List<ImageResponse> images, Double averageRating, int reviewCount,
        DestinationInfo destination, RestaurantInfo restaurant) {

    public static PlacePage from(Place place) {
        return new PlacePage(place.getId(), place.getType(), place.getName(), place.getSlug(),
                place.getShortDescription(), place.getDescription(), CategoryResponse.from(place.getCategory()),
                place.getAddress(), place.getArea(), AreaRef.from(place.getLocality()), place.getScope(),
                place.getLatitude(), place.getLongitude(), place.getPhone(), place.getWebsiteUrl(), place.getSource(),
                place.getVerificationStatus(), CoimbatoreTime.dateOf(place.getLastVerifiedAt()), place.getClosure(),
                OpeningHours.from(place), place.getImages().stream().map(ImageResponse::from).toList(),
                place.getAverageRating(), place.getReviewCount(),
                DestinationInfo.from(place), RestaurantInfo.from(place));
    }
}
