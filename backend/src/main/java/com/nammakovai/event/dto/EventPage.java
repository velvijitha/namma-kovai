package com.nammakovai.event.dto;

import com.nammakovai.area.dto.AreaRef;
import com.nammakovai.category.dto.CategoryResponse;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.event.Event;
import com.nammakovai.event.EventMode;
import com.nammakovai.event.EventStatus;
import com.nammakovai.place.VerificationStatus;
import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Everything on the page of one event.
 *
 * @param checkedOn null while the event needs verification
 */
public record EventPage(Long id, String slug, String title, String summary, String description,
        CategoryResponse category, LocalDate startDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
        String dateNote, String organizerName, String organizerUrl, EventMode mode, String venueName, PlaceRef venue,
        AreaRef locality, String registrationUrl, LocalDate registrationDeadline, String priceNote, String audience,
        EventStatus status, VerificationStatus verification, String sourceUrl, LocalDate checkedOn) {

    public static EventPage from(Event event) {
        return new EventPage(event.getId(), event.getSlug(), event.getTitle(), event.getSummary(),
                event.getDescription(), CategoryResponse.from(event.getCategory()), event.getStartDate(),
                event.getEndDate(), event.getStartTime(), event.getEndTime(), event.getDateNote(),
                event.getOrganizerName(), event.getOrganizerUrl(), event.getMode(), event.getVenueName(),
                PlaceRef.from(event.getVenuePlace()), AreaRef.from(event.getLocality()), event.getRegistrationUrl(),
                event.getRegistrationDeadline(), event.getPriceNote(), event.getAudience(), event.getStatus(),
                event.getVerificationStatus(), event.getSourceUrl(), CoimbatoreTime.dateOf(event.getLastCheckedAt()));
    }
}
