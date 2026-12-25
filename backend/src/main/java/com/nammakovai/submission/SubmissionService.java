package com.nammakovai.submission;

import com.nammakovai.audit.AuditAction;
import com.nammakovai.audit.AuditEntity;
import com.nammakovai.audit.AuditService;
import com.nammakovai.category.Category;
import com.nammakovai.category.CategoryKind;
import com.nammakovai.category.CategoryRepository;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.common.exception.ConflictException;
import com.nammakovai.common.exception.InvalidFieldException;
import com.nammakovai.common.exception.ResourceNotFoundException;
import com.nammakovai.common.validation.Texts;
import com.nammakovai.event.Event;
import com.nammakovai.event.EventRepository;
import com.nammakovai.event.EventStatus;
import com.nammakovai.place.Place;
import com.nammakovai.place.PlaceRepository;
import com.nammakovai.place.PlaceStatus;
import com.nammakovai.submission.dto.ReviewDecision;
import com.nammakovai.submission.dto.SubmissionPayload;
import com.nammakovai.submission.dto.SubmissionRequest;
import com.nammakovai.submission.dto.SubmissionResponse;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * "Suggest an edit" and "Add a listing". A suggestion never changes public data by itself:
 * an administrator checks the evidence, edits the listing, then approves the suggestion.
 */
@Service
@Transactional
public class SubmissionService {

    /** Stops one account from flooding the review queue. */
    static final int MAX_PENDING_PER_USER = 10;

    private final SubmissionRepository submissions;
    private final PlaceRepository places;
    private final EventRepository events;
    private final CategoryRepository categories;
    private final AuditService audit;
    private final JsonMapper json;

    SubmissionService(SubmissionRepository submissions, PlaceRepository places, EventRepository events,
            CategoryRepository categories, AuditService audit, JsonMapper json) {
        this.submissions = submissions;
        this.places = places;
        this.events = events;
        this.categories = categories;
        this.audit = audit;
        this.json = json;
    }

    public SubmissionResponse submit(Long userId, SubmissionRequest request) {
        if (submissions.countByUserIdAndStatus(userId, SubmissionStatus.PENDING) >= MAX_PENDING_PER_USER) {
            throw new ConflictException("You already have " + MAX_PENDING_PER_USER
                    + " suggestions waiting for review. Please wait until we have looked at them.");
        }
        String message = Texts.withoutHtml(request.message());
        if (message == null || message.length() < 10) {
            throw new InvalidFieldException("message", "must have at least 10 letters of text");
        }
        Submission submission = switch (request.type()) {
            case PLACE_CORRECTION -> new Submission(userId, request.type(), publicPlace(request.placeSlug()), null,
                    toJson(new SubmissionPayload(message, request.evidenceUrl(), null, null, null, null)));
            case EVENT_CORRECTION -> new Submission(userId, request.type(), null, publicEvent(request.eventSlug()),
                    toJson(new SubmissionPayload(message, request.evidenceUrl(), null, null, null, null)));
            case NEW_LISTING, NEW_EVENT -> newListing(userId, request, message);
            default -> throw new InvalidFieldException("type",
                    "must be PLACE_CORRECTION, EVENT_CORRECTION, NEW_LISTING or NEW_EVENT");
        };
        submissions.saveAndFlush(submission);
        return SubmissionResponse.from(submission, fromJson(submission.getPayload()), false);
    }

    @Transactional(readOnly = true)
    public List<SubmissionResponse> mine(Long userId) {
        return submissions.findByUserIdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(found -> SubmissionResponse.from(found, fromJson(found.getPayload()), false))
                .toList();
    }

    // ---- Administrators ----------------------------------------------------

    /** Oldest first: the queue is worked through in the order it arrived. */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public PageResponse<SubmissionResponse> listForReview(SubmissionStatus status, PageParams page) {
        var found = submissions.findByStatus(status == null ? SubmissionStatus.PENDING : status,
                page.sortedBy(Sort.by("createdAt", "id")));
        return PageResponse.of(found, submission -> SubmissionResponse.from(submission,
                fromJson(submission.getPayload()), true));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public SubmissionResponse getForReview(Long id) {
        Submission submission = find(id);
        return SubmissionResponse.from(submission, fromJson(submission.getPayload()), true);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public SubmissionResponse review(Long id, Long adminId, SubmissionStatus decision, ReviewDecision body) {
        Submission submission = find(id);
        if (submission.getStatus() != SubmissionStatus.PENDING) {
            throw new ConflictException("This suggestion was already " + submission.getStatus().name().toLowerCase()
                    + ".");
        }
        SubmissionResponse before = SubmissionResponse.from(submission, fromJson(submission.getPayload()), true);
        submission.review(decision, adminId, Texts.withoutHtml(body.note()), Instant.now());
        submissions.saveAndFlush(submission);
        SubmissionResponse after = SubmissionResponse.from(submission, fromJson(submission.getPayload()), true);
        audit.record(decision == SubmissionStatus.APPROVED ? AuditAction.APPROVE : AuditAction.REJECT,
                AuditEntity.SUBMISSION, submission.getId(), before, after);
        return after;
    }

    // ---- Helpers -----------------------------------------------------------

    private Submission newListing(Long userId, SubmissionRequest request, String message) {
        String name = Texts.withoutHtml(request.name());
        if (name == null || name.length() < 2) {
            throw new InvalidFieldException("name", "is needed for a new listing");
        }
        if (request.categoryId() == null) {
            throw new InvalidFieldException("categoryId", "is needed for a new listing");
        }
        boolean event = request.type() == SubmissionType.NEW_EVENT;
        Category category = categories.findById(request.categoryId())
                .filter(found -> (found.getKind() == CategoryKind.EVENT) == event)
                .orElseThrow(() -> new InvalidFieldException("categoryId",
                        event ? "is not an event category" : "is not a category for places"));
        return new Submission(userId, request.type(), null, null, toJson(new SubmissionPayload(message,
                request.evidenceUrl(), name, category.getId(), category.getName(), Texts.withoutHtml(request.area()))));
    }

    private Submission find(Long id) {
        return submissions.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("This suggestion does not exist."));
    }

    private Place publicPlace(String slug) {
        if (slug == null) {
            throw new InvalidFieldException("placeSlug", "is needed for a correction");
        }
        return places.findBySlugAndStatus(slug, PlaceStatus.ACTIVE)
                .orElseThrow(() -> new ResourceNotFoundException("This place does not exist."));
    }

    private Event publicEvent(String slug) {
        if (slug == null) {
            throw new InvalidFieldException("eventSlug", "is needed for a correction");
        }
        return events.findBySlugAndStatusIn(slug, EnumSet.of(EventStatus.PUBLISHED, EventStatus.POSTPONED,
                        EventStatus.CANCELLED))
                .orElseThrow(() -> new ResourceNotFoundException("This event does not exist."));
    }

    private String toJson(SubmissionPayload payload) {
        return json.writeValueAsString(payload);
    }

    private SubmissionPayload fromJson(String payload) {
        return json.readValue(payload, SubmissionPayload.class);
    }
}
