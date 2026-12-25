package com.nammakovai.event;

import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.common.cache.PublicCache;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.event.dto.EventCard;
import com.nammakovai.event.dto.EventPage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.Arrays;
import java.util.List;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.type.TypeReference;

@RestController
@RequestMapping("/api/v1/events")
@Tag(name = "Events")
public class EventController {

    private static final TypeReference<PageResponse<EventCard>> CARDS = new TypeReference<>() {
    };
    private static final TypeReference<EventPage> PAGE = new TypeReference<>() {
    };

    private final EventService eventService;
    private final PublicCache cache;

    public EventController(EventService eventService, PublicCache cache) {
        this.eventService = eventService;
        this.cache = cache;
    }

    @GetMapping
    @Operation(summary = "List events: upcoming (default, soonest first) or past. Filters are optional")
    public PageResponse<EventCard> list(
            @RequestParam(defaultValue = "UPCOMING") EventService.When when,
            @RequestParam(required = false) @Size(max = 80) String category,
            @RequestParam(required = false) @Size(max = 80) String area,
            @RequestParam(required = false) @Size(max = 60) String q,
            @Valid @ParameterObject PageParams page) {
        if (q != null) {
            return eventService.list(when, category, area, q, page);
        }
        // "Upcoming" means something else tomorrow, so today's date belongs to the question.
        return cache.get("events", Arrays.asList(CoimbatoreTime.today(), when, category, area, page), CARDS,
                () -> eventService.list(when, category, area, null, page));
    }

    @GetMapping("/{slug}")
    @Operation(summary = "Show one event")
    public EventPage get(@PathVariable String slug) {
        return cache.get("event", List.of(CoimbatoreTime.today(), slug), PAGE, () -> eventService.getBySlug(slug));
    }
}
