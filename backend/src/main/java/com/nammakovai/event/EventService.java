package com.nammakovai.event;

import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.common.exception.ResourceNotFoundException;
import com.nammakovai.common.validation.Texts;
import com.nammakovai.event.dto.EventCard;
import com.nammakovai.event.dto.EventPage;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What visitors see: published, postponed and cancelled events. */
@Service
@Transactional(readOnly = true)
public class EventService {

    static final Set<EventStatus> PUBLIC = EnumSet.of(EventStatus.PUBLISHED, EventStatus.POSTPONED,
            EventStatus.CANCELLED);

    /** UPCOMING also includes events that are happening today. */
    public enum When {
        UPCOMING, PAST
    }

    private final EventRepository events;

    public EventService(EventRepository events) {
        this.events = events;
    }

    public PageResponse<EventCard> list(When when, String category, String area, String search, PageParams page) {
        LocalDate today = CoimbatoreTime.today();
        PageRequest request = PageRequest.of(page.page(), page.size());
        String pattern = likePattern(search);
        var found = when == When.PAST
                ? events.findPast(PUBLIC, Texts.clean(category), Texts.clean(area), pattern, today, request)
                : events.findUpcoming(PUBLIC, Texts.clean(category), Texts.clean(area), pattern, today, request);
        return PageResponse.of(found, EventCard::from);
    }

    public EventPage getBySlug(String slug) {
        return events.findBySlugAndStatusIn(slug, PUBLIC)
                .map(EventPage::from)
                .orElseThrow(() -> new ResourceNotFoundException("This event does not exist."));
    }

    /** The same "contains" search as for places; % and _ are escaped. */
    private static String likePattern(String search) {
        String text = Texts.clean(search);
        if (text == null) {
            return null;
        }
        return "%" + text.toLowerCase(Locale.ROOT).replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }
}
