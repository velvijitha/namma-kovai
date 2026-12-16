package com.nammakovai.review;

import com.nammakovai.place.Place;
import com.nammakovai.user.User;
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
import org.hibernate.annotations.CreationTimestamp;

/** The stars and words one user gave one place. The database allows only one per user and place. */
@Entity
@Table(name = "reviews")
public class Review {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "place_id", nullable = false, updatable = false)
    private Place place;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User author;

    @Column(nullable = false)
    private int rating;

    @Column(length = 100)
    private String title;

    @Column(length = 2000)
    private String body;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReviewStatus status = ReviewStatus.VISIBLE;

    @Column(name = "moderated_by")
    private Long moderatedBy;

    @Column(name = "moderated_at")
    private Instant moderatedAt;

    @Column(name = "moderation_reason", length = 300)
    private String moderationReason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected Review() {
    }

    public Review(Place place, User author) {
        this.place = place;
        this.author = author;
    }

    public void write(int newRating, String newTitle, String newBody) {
        this.rating = newRating;
        this.title = newTitle;
        this.body = newBody;
    }

    public void hide(Long adminId, String reason) {
        this.status = ReviewStatus.HIDDEN;
        this.moderatedBy = adminId;
        this.moderatedAt = Instant.now();
        this.moderationReason = reason;
    }

    /** Who hid it and why is still in the audit log. */
    public void unhide() {
        this.status = ReviewStatus.VISIBLE;
        this.moderatedBy = null;
        this.moderatedAt = null;
        this.moderationReason = null;
    }

    public boolean isHidden() {
        return status == ReviewStatus.HIDDEN;
    }

    public boolean isWrittenBy(Long userId) {
        return author.getId().equals(userId);
    }

    public Long getId() {
        return id;
    }

    public Place getPlace() {
        return place;
    }

    public User getAuthor() {
        return author;
    }

    public int getRating() {
        return rating;
    }

    public String getTitle() {
        return title;
    }

    public String getBody() {
        return body;
    }

    public ReviewStatus getStatus() {
        return status;
    }

    public Long getModeratedBy() {
        return moderatedBy;
    }

    public Instant getModeratedAt() {
        return moderatedAt;
    }

    public String getModerationReason() {
        return moderationReason;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
