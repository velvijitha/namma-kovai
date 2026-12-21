package com.nammakovai.submission;

import com.nammakovai.event.Event;
import com.nammakovai.place.Place;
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
import java.time.Instant;
import org.hibernate.annotations.ColumnTransformer;
import org.hibernate.annotations.CreationTimestamp;

/**
 * A suggestion from a visitor: a correction or a new listing. It is a PROPOSAL: nothing
 * public changes until an administrator checks the evidence and edits the listing.
 */
@Entity
@Table(name = "user_submissions")
public class Submission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private Long userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "submission_type", nullable = false, length = 30, updatable = false)
    private SubmissionType type;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_place_id", updatable = false)
    private Place targetPlace;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "target_event_id", updatable = false)
    private Event targetEvent;

    /** JSON text (see SubmissionPayload). The column is jsonb, so the value is cast on the way in. */
    @Column(nullable = false, columnDefinition = "jsonb", updatable = false)
    @ColumnTransformer(write = "CAST(? AS jsonb)")
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private SubmissionStatus status = SubmissionStatus.PENDING;

    @Column(name = "reviewer_id")
    private Long reviewerId;

    @Column(name = "reviewer_note", length = 500)
    private String reviewerNote;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Submission() {
    }

    public Submission(Long userId, SubmissionType type, Place targetPlace, Event targetEvent, String payload) {
        this.userId = userId;
        this.type = type;
        this.targetPlace = targetPlace;
        this.targetEvent = targetEvent;
        this.payload = payload;
    }

    public void review(SubmissionStatus decision, Long reviewer, String note, Instant when) {
        this.status = decision;
        this.reviewerId = reviewer;
        this.reviewerNote = note;
        this.reviewedAt = when;
    }

    public Long getId() {
        return id;
    }

    public Long getUserId() {
        return userId;
    }

    public SubmissionType getType() {
        return type;
    }

    public Place getTargetPlace() {
        return targetPlace;
    }

    public Event getTargetEvent() {
        return targetEvent;
    }

    public String getPayload() {
        return payload;
    }

    public SubmissionStatus getStatus() {
        return status;
    }

    public Long getReviewerId() {
        return reviewerId;
    }

    public String getReviewerNote() {
        return reviewerNote;
    }

    public Instant getReviewedAt() {
        return reviewedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
