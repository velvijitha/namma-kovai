package com.nammakovai.event.dto;

import static com.nammakovai.common.validation.Texts.clean;

import com.nammakovai.event.EventMode;
import com.nammakovai.place.VerificationStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * The admin form for an event. Leave out what is not confirmed: the website then says
 * "not announced" instead of showing a guess.
 *
 * @param slug          the web address part; empty = made from the title
 * @param venuePlaceId  the venue's page on this site (for example a college), if it has one
 * @param startTime     Coimbatore time; empty = not announced
 * @param dateNote      e.g. "Listings show both 10 and 13 February"
 * @param sourceUrl     where we saw the event: the organiser's page or an event platform
 * @param verification  empty = NEEDS_VERIFICATION
 * @param checkedOn     the day the listing was checked or seen on the platform
 * @param version       the version you opened for editing (not needed when creating)
 */
public record EventRequest(
        @Size(max = 170) @Pattern(regexp = SLUG, message = "may only have small letters, digits and single dashes")
        String slug,
        @NotNull Long categoryId,
        @NotNull @Size(min = 3, max = 150) String title,
        @NotNull @Size(min = 10, max = 250) String summary,
        @Size(max = 5000) String description,
        @Size(max = 150) String organizerName,
        @Size(max = 500) @Pattern(regexp = URL, message = URL_MESSAGE) String organizerUrl,
        EventMode mode,
        @Size(max = 150) String venueName,
        Long venuePlaceId,
        Long areaId,
        @NotNull LocalDate startDate,
        @NotNull LocalDate endDate,
        LocalTime startTime,
        LocalTime endTime,
        @Size(max = 200) String dateNote,
        @Size(max = 500) @Pattern(regexp = URL, message = URL_MESSAGE) String registrationUrl,
        LocalDate registrationDeadline,
        @Size(max = 100) String priceNote,
        @Size(max = 200) String audience,
        @NotNull @Size(max = 500) @Pattern(regexp = URL, message = URL_MESSAGE) String sourceUrl,
        VerificationStatus verification,
        LocalDate checkedOn,
        Integer version) {

    static final String SLUG = "[a-z0-9]+(-[a-z0-9]+)*";
    static final String URL = "https?://\\S+";
    static final String URL_MESSAGE = "must start with http:// or https://";

    public EventRequest {
        slug = clean(slug);
        title = clean(title);
        summary = clean(summary);
        description = clean(description);
        organizerName = clean(organizerName);
        organizerUrl = clean(organizerUrl);
        venueName = clean(venueName);
        dateNote = clean(dateNote);
        registrationUrl = clean(registrationUrl);
        priceNote = clean(priceNote);
        audience = clean(audience);
        sourceUrl = clean(sourceUrl);
        verification = verification == null ? VerificationStatus.NEEDS_VERIFICATION : verification;
    }
}
