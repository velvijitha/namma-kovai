package com.nammakovai.event.dto;

import com.nammakovai.event.Event;
import com.nammakovai.event.EventStatus;

/** What the admin form needs. The audit log stores the same shape as "before" and "after". */
public record AdminEventResponse(Long id, EventStatus status, int version, EventPage event, Long categoryId,
        Long venuePlaceId, Long areaId) {

    public static AdminEventResponse from(Event event) {
        return new AdminEventResponse(event.getId(), event.getStatus(), event.getVersion(), EventPage.from(event),
                event.getCategory().getId(),
                event.getVenuePlace() == null ? null : event.getVenuePlace().getId(),
                event.getLocality() == null ? null : event.getLocality().getId());
    }
}
