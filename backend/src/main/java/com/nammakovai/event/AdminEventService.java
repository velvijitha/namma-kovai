package com.nammakovai.event;

import com.nammakovai.area.Area;
import com.nammakovai.area.AreaRepository;
import com.nammakovai.audit.AuditAction;
import com.nammakovai.audit.AuditEntity;
import com.nammakovai.audit.AuditService;
import com.nammakovai.category.Category;
import com.nammakovai.category.CategoryKind;
import com.nammakovai.category.CategoryRepository;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.common.exception.ConflictException;
import com.nammakovai.common.exception.InvalidFieldException;
import com.nammakovai.common.exception.ResourceNotFoundException;
import com.nammakovai.event.dto.AdminEventResponse;
import com.nammakovai.event.dto.EventRequest;
import com.nammakovai.place.Place;
import com.nammakovai.place.PlaceRepository;
import com.nammakovai.place.PlaceStatus;
import com.nammakovai.place.Slugs;
import com.nammakovai.place.VerificationStatus;
import java.util.Set;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Everything administrators do with events. Every change writes an audit entry. */
@Service
@PreAuthorize("hasRole('ADMIN')")
@Transactional
public class AdminEventService {

    private final EventRepository events;
    private final CategoryRepository categories;
    private final PlaceRepository places;
    private final AreaRepository areas;
    private final AuditService audit;

    AdminEventService(EventRepository events, CategoryRepository categories, PlaceRepository places,
            AreaRepository areas, AuditService audit) {
        this.events = events;
        this.categories = categories;
        this.places = places;
        this.areas = areas;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminEventResponse> list(EventStatus status, PageParams page) {
        return PageResponse.of(events.findForAdmin(status, page.sortedBy(Sort.by("startDate", "id"))),
                AdminEventResponse::from);
    }

    @Transactional(readOnly = true)
    public AdminEventResponse get(Long id) {
        return AdminEventResponse.from(find(id));
    }

    public AdminEventResponse create(Long adminId, EventRequest request) {
        Event event = new Event(adminId);
        fill(event, request);
        events.saveAndFlush(event);
        AdminEventResponse after = AdminEventResponse.from(event);
        audit.record(AuditAction.CREATE, AuditEntity.EVENT, event.getId(), null, after);
        return after;
    }

    public AdminEventResponse update(Long id, EventRequest request) {
        Event event = find(id);
        if (request.version() == null) {
            throw new InvalidFieldException("version", "is needed when editing");
        }
        if (request.version() != event.getVersion()) {
            throw new OptimisticLockingFailureException("Event " + id + " has changed");
        }
        return saveChange(event, AuditAction.UPDATE, () -> fill(event, request));
    }

    // ---- Status ------------------------------------------------------------

    /** Also brings a postponed event back once it has new dates. */
    public AdminEventResponse publish(Long id) {
        return changeStatus(find(id), Set.of(EventStatus.DRAFT, EventStatus.POSTPONED), EventStatus.PUBLISHED,
                AuditAction.PUBLISH);
    }

    public AdminEventResponse postpone(Long id) {
        return changeStatus(find(id), Set.of(EventStatus.PUBLISHED), EventStatus.POSTPONED, AuditAction.UPDATE);
    }

    /** Stays visible with a "Cancelled" label, so people who planned to go find out. */
    public AdminEventResponse cancel(Long id) {
        return changeStatus(find(id), Set.of(EventStatus.PUBLISHED, EventStatus.POSTPONED), EventStatus.CANCELLED,
                AuditAction.CANCEL);
    }

    public AdminEventResponse archive(Long id) {
        return changeStatus(find(id), Set.of(EventStatus.DRAFT, EventStatus.PUBLISHED, EventStatus.POSTPONED,
                EventStatus.CANCELLED), EventStatus.ARCHIVED, AuditAction.ARCHIVE);
    }

    public AdminEventResponse restore(Long id) {
        return changeStatus(find(id), Set.of(EventStatus.ARCHIVED), EventStatus.DRAFT, AuditAction.RESTORE);
    }

    private AdminEventResponse changeStatus(Event event, Set<EventStatus> allowedFrom, EventStatus to,
            AuditAction action) {
        if (!allowedFrom.contains(event.getStatus())) {
            throw new ConflictException("This is not possible while the event has the status " + event.getStatus() + ".");
        }
        return saveChange(event, action, () -> event.changeStatus(to));
    }

    // ---- Helpers -----------------------------------------------------------

    private void fill(Event event, EventRequest request) {
        checkRules(request);
        Category category = categories.findById(request.categoryId())
                .filter(found -> found.getKind() == CategoryKind.EVENT)
                .orElseThrow(() -> new InvalidFieldException("categoryId", "is not an event category"));
        Place venue = request.venuePlaceId() == null ? null : places.findById(request.venuePlaceId())
                .filter(found -> found.getStatus() == PlaceStatus.ACTIVE)
                .orElseThrow(() -> new InvalidFieldException("venuePlaceId", "is not a published place"));
        Area area = request.areaId() == null ? null : areas.findById(request.areaId())
                .orElseThrow(() -> new InvalidFieldException("areaId", "is not an area in our list"));
        event.apply(request, category, venue, area, slugFor(event, request));
    }

    /** The database checks the same; here each problem gets a clear message on its field. */
    private static void checkRules(EventRequest request) {
        if (request.endDate().isBefore(request.startDate())) {
            throw new InvalidFieldException("endDate", "must not be before the start date");
        }
        if (request.endTime() != null && request.startTime() == null) {
            throw new InvalidFieldException("startTime", "is needed when an end time is given");
        }
        if (request.endTime() != null && request.startDate().equals(request.endDate())
                && request.endTime().isBefore(request.startTime())) {
            throw new InvalidFieldException("endTime", "must not be before the start time on a one-day event");
        }
        if (request.registrationDeadline() != null && request.registrationDeadline().isAfter(request.endDate())) {
            throw new InvalidFieldException("registrationDeadline", "must not be after the event has ended");
        }
        if (request.checkedOn() != null && request.checkedOn().isAfter(CoimbatoreTime.today())) {
            throw new InvalidFieldException("checkedOn", "must not be in the future");
        }
        if (request.verification() == VerificationStatus.NEEDS_VERIFICATION) {
            if (request.checkedOn() != null) {
                throw new InvalidFieldException("checkedOn", "must be empty while the event needs verification");
            }
        } else if (request.checkedOn() == null) {
            throw new InvalidFieldException("checkedOn", "is needed: the day the event was checked");
        }
    }

    /** An existing event keeps its slug, so shared links keep working. */
    private String slugFor(Event event, EventRequest request) {
        if (request.slug() != null) {
            if (!request.slug().equals(event.getSlug()) && events.existsBySlug(request.slug())) {
                throw new InvalidFieldException("slug", "is already used by another event");
            }
            return request.slug();
        }
        if (event.getSlug() != null) {
            return event.getSlug();
        }
        String base = Slugs.simplify(request.title());
        if (base.isEmpty()) {
            throw new InvalidFieldException("slug", "is needed, because the title has no English letters or digits");
        }
        String slug = base;
        for (int number = 2; events.existsBySlug(slug); number++) {
            slug = base + "-" + number;
        }
        return slug;
    }

    private AdminEventResponse saveChange(Event event, AuditAction action, Runnable change) {
        AdminEventResponse before = AdminEventResponse.from(event);
        change.run();
        events.saveAndFlush(event);
        AdminEventResponse after = AdminEventResponse.from(event);
        if (!after.equals(before)) {
            audit.record(action, AuditEntity.EVENT, event.getId(), before, after);
        }
        return after;
    }

    private Event find(Long id) {
        return events.findById(id).orElseThrow(() -> new ResourceNotFoundException("This event does not exist."));
    }
}
