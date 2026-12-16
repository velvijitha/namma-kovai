package com.nammakovai.place.dto;

import static com.nammakovai.common.validation.Texts.clean;

import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.place.Place;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * The part of the admin form that destinations and restaurants share.
 *
 * @param source     where the details come from: a web address, or "Checked in person"
 * @param verifiedOn the day an admin checked the details; empty = not verified
 */
public record PlaceDetails(
        @NotNull Long categoryId,
        @NotNull @Size(min = 2, max = 120) String name,
        @NotNull @Size(min = 10, max = 200) String shortDescription,
        @Size(max = 5000) String description,
        @Size(max = 300) String address,
        @Size(max = 80) String area,
        @NotNull @DecimalMin(value = "10", message = OUTSIDE) @DecimalMax(value = "12", message = OUTSIDE)
        Double latitude,
        @NotNull @DecimalMin(value = "76", message = OUTSIDE) @DecimalMax(value = "78", message = OUTSIDE)
        Double longitude,
        @Pattern(regexp = "[0-9+() -]{5,20}", message = "must be a phone number") String phone,
        @Size(max = 500) @Pattern(regexp = "https?://\\S+", message = "must start with http:// or https://")
        String websiteUrl,
        @Size(max = 500) String source,
        LocalDate verifiedOn) {

    private static final String OUTSIDE = "is not near Coimbatore (latitude is about 11, longitude about 77)";

    public PlaceDetails {
        name = clean(name);
        shortDescription = clean(shortDescription);
        description = clean(description);
        address = clean(address);
        area = clean(area);
        phone = clean(phone);
        websiteUrl = clean(websiteUrl);
        source = clean(source);
    }

    public static PlaceDetails from(Place place) {
        return new PlaceDetails(place.getCategory().getId(), place.getName(), place.getShortDescription(),
                place.getDescription(), place.getAddress(), place.getArea(), place.getLatitude(), place.getLongitude(),
                place.getPhone(), place.getWebsiteUrl(), place.getSource(),
                CoimbatoreTime.dateOf(place.getLastVerifiedAt()));
    }
}
