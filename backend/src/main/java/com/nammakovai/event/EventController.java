package com.nammakovai.event;

import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.event.dto.EventCard;
import com.nammakovai.event.dto.EventPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/events")
@Tag(name = "Events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping
    @Operation(summary = "List events: upcoming (default, soonest first) or past. Filters are optional")
    public PageResponse<EventCard> list(
            @RequestParam(defaultValue = "UPCOMING") EventService.When when,
            @RequestParam(required = false) @Size(max = 80) String category,
            @RequestParam(required = false) @Size(max = 80) String area,
            @RequestParam(required = false) @Size(max = 60) String q,
            @Valid @ParameterObject PageParams page) {
        return eventService.list(when, category, area, q, page);
    }

    @GetMapping("/{slug}")
    @Operation(summary = "Show one event")
    public EventPage get(@PathVariable String slug) {
        return eventService.getBySlug(slug);
    }
}
