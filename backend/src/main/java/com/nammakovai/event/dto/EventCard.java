package com.nammakovai.event.dto;

import com.nammakovai.area.dto.AreaRef;
import com.nammakovai.category.dto.CategoryResponse;
import com.nammakovai.event.Event;
import com.nammakovai.event.EventMode;
import com.nammakovai.event.EventStatus;
import com.nammakovai.place.VerificationStatus;
import java.time.LocalDate;
import java.time.LocalTime;

/** The short version for lists. Times are null when they were not announced. */
public record EventCard(Long id, String slug, String title, String summary, CategoryResponse category,
        LocalDate startDate, LocalDate endDate, LocalTime startTime, LocalTime endTime, String dateNote,
        String venueName, PlaceRef venue, AreaRef locality, EventMode mode, String priceNote, EventStatus status,
        VerificationStatus verification) {

    public static EventCard from(Event event) {
        return new EventCard(event.getId(), event.getSlug(), event.getTitle(), event.getSummary(),
                CategoryResponse.from(event.getCategory()), event.getStartDate(), event.getEndDate(),
                event.getStartTime(), event.getEndTime(), event.getDateNote(), event.getVenueName(),
                PlaceRef.from(event.getVenuePlace()), AreaRef.from(event.getLocality()), event.getMode(),
                event.getPriceNote(), event.getStatus(), event.getVerificationStatus());
    }
}
