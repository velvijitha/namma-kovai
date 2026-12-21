package com.nammakovai.event;

import com.nammakovai.area.Area;
import com.nammakovai.category.Category;
import com.nammakovai.common.CoimbatoreTime;
import com.nammakovai.event.dto.EventRequest;
import com.nammakovai.place.Place;
import com.nammakovai.place.VerificationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import org.hibernate.annotations.CreationTimestamp;

/**
 * A hackathon, meetup, conference, concert, festival and so on. Many listings only give
 * the dates, so times, organiser, mode and venue may stay empty: we never fill them in by
 * guessing.
 */
@Entity
@Table(name = "events")
public class Event {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private Category category;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 170)
    private String slug;

    @Column(nullable = false, length = 250)
    private String summary;

    @Column(length = 5000)
    private String description;

    @Column(name = "organizer_name", length = 150)
    private String organizerName;

    @Column(name = "organizer_url", length = 500)
    private String organizerUrl;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private EventMode mode;

    @Column(name = "venue_name", length = 150)
    private String venueName;

    /** The venue's own page on this site, e.g. a college. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "venue_place_id")
    private Place venuePlace;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "area_id")
    private Area locality;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "start_time")
    private LocalTime startTime;

    @Column(name = "end_time")
    private LocalTime endTime;

    @Column(name = "date_note", length = 200)
    private String dateNote;

    @Column(name = "registration_url", length = 500)
    private String registrationUrl;

    @Column(name = "registration_deadline")
    private LocalDate registrationDeadline;

    @Column(name = "price_note", length = 100)
    private String priceNote;

    @Column(length = 200)
    private String audience;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private EventStatus status = EventStatus.DRAFT;

    @Enumerated(EnumType.STRING)
    @Column(name = "verification_status", nullable = false, length = 20)
    private VerificationStatus verificationStatus = VerificationStatus.NEEDS_VERIFICATION;

    @Column(name = "source_url", nullable = false, length = 500)
    private String sourceUrl;

    @Column(name = "last_checked_at")
    private Instant lastCheckedAt;

    @Column(name = "created_by", updatable = false)
    private Long createdBy;

    @Version
    @Column(nullable = false)
    private int version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Event() {
    }

    public Event(Long createdBy) {
        this.createdBy = createdBy;
    }

    /** Copies the admin form. The service has already checked the rules. */
    public void apply(EventRequest request, Category newCategory, Place newVenuePlace, Area newLocality,
            String newSlug) {
        this.category = newCategory;
        this.slug = newSlug;
        this.title = request.title();
        this.summary = request.summary();
        this.description = request.description();
        this.organizerName = request.organizerName();
        this.organizerUrl = request.organizerUrl();
        this.mode = request.mode();
        this.venueName = request.venueName();
        this.venuePlace = newVenuePlace;
        this.locality = newLocality;
        this.startDate = request.startDate();
        this.endDate = request.endDate();
        this.startTime = request.startTime();
        this.endTime = request.endTime();
        this.dateNote = request.dateNote();
        this.registrationUrl = request.registrationUrl();
        this.registrationDeadline = request.registrationDeadline();
        this.priceNote = request.priceNote();
        this.audience = request.audience();
        this.sourceUrl = request.sourceUrl();
        this.verificationStatus = request.verification();
        this.lastCheckedAt = CoimbatoreTime.startOf(request.checkedOn());
    }

    public void changeStatus(EventStatus newStatus) {
        this.status = newStatus;
    }

    public Long getId() {
        return id;
    }

    public Category getCategory() {
        return category;
    }

    public String getTitle() {
        return title;
    }

    public String getSlug() {
        return slug;
    }

    public String getSummary() {
        return summary;
    }

    public String getDescription() {
        return description;
    }

    public String getOrganizerName() {
        return organizerName;
    }

    public String getOrganizerUrl() {
        return organizerUrl;
    }

    public EventMode getMode() {
        return mode;
    }

    public String getVenueName() {
        return venueName;
    }

    public Place getVenuePlace() {
        return venuePlace;
    }

    public Area getLocality() {
        return locality;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public String getDateNote() {
        return dateNote;
    }

    public String getRegistrationUrl() {
        return registrationUrl;
    }

    public LocalDate getRegistrationDeadline() {
        return registrationDeadline;
    }

    public String getPriceNote() {
        return priceNote;
    }

    public String getAudience() {
        return audience;
    }

    public EventStatus getStatus() {
        return status;
    }

    public VerificationStatus getVerificationStatus() {
        return verificationStatus;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public Instant getLastCheckedAt() {
        return lastCheckedAt;
    }

    public int getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
