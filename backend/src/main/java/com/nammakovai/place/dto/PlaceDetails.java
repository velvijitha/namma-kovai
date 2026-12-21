package com.nammakovai.place.dto;

import static com.nammakovai.common.validation.Texts.clean;

import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.place.Closure;
import com.nammakovai.place.Place;
import com.nammakovai.place.Scope;
import com.nammakovai.place.VerificationStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/**
 * The part of the admin form that every kind of place shares.
 *
 * @param area         the text on the card, e.g. "R.S. Puram and other branches"
 * @param areaId       the area page the place appears on; empty = none
 * @param latitude     empty together with longitude = no checked map pin yet
 * @param scope        CITY (default) or DISTRICT for day trips
 * @param source       where the details come from: a web address, or "Checked in person"
 * @param verification empty = VERIFIED when verifiedOn is given, otherwise NEEDS_VERIFICATION
 * @param verifiedOn   the day the details were checked, or seen on a platform
 * @param closure      empty = no closure known
 */
public record PlaceDetails(
        @NotNull Long categoryId,
        @NotNull @Size(min = 2, max = 120) String name,
        @NotNull @Size(min = 10, max = 200) String shortDescription,
        @Size(max = 5000) String description,
        @Size(max = 300) String address,
        @Size(max = 80) String area,
        Long areaId,
        @DecimalMin(value = "10", message = OUTSIDE) @DecimalMax(value = "12", message = OUTSIDE)
        Double latitude,
        @DecimalMin(value = "76", message = OUTSIDE) @DecimalMax(value = "78", message = OUTSIDE)
        Double longitude,
        Scope scope,
        @Pattern(regexp = "[0-9+() -]{5,20}", message = "must be a phone number") String phone,
        @Size(max = 500) @Pattern(regexp = "https?://\\S+", message = "must start with http:// or https://")
        String websiteUrl,
        @Size(max = 500) String source,
        VerificationStatus verification,
        LocalDate verifiedOn,
        Closure closure) {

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
        scope = scope == null ? Scope.CITY : scope;
        // Older clients only send a date: a date then means "verified".
        if (verification == null) {
            verification = verifiedOn == null ? VerificationStatus.NEEDS_VERIFICATION : VerificationStatus.VERIFIED;
        }
    }

    public boolean hasPin() {
        return latitude != null && longitude != null;
    }

    public static PlaceDetails from(Place place) {
        return new PlaceDetails(place.getCategory().getId(), place.getName(), place.getShortDescription(),
                place.getDescription(), place.getAddress(), place.getArea(),
                place.getLocality() == null ? null : place.getLocality().getId(),
                place.getLatitude(), place.getLongitude(), place.getScope(), place.getPhone(), place.getWebsiteUrl(),
                place.getSource(), place.getVerificationStatus(), CoimbatoreTime.dateOf(place.getLastVerifiedAt()),
                place.getClosure());
    }
}
