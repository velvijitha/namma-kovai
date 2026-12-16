package com.nammakovai.review;

import com.nammakovai.audit.AuditAction;
import com.nammakovai.audit.AuditEntity;
import com.nammakovai.audit.AuditService;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.common.exception.ConflictException;
import com.nammakovai.common.exception.ResourceNotFoundException;
import com.nammakovai.place.PlaceRepository;
import com.nammakovai.review.dto.AdminReviewResponse;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administrators can hide a review and bring it back, but never edit somebody's words or
 * stars. A hidden review does not count for the rating.
 */
@Service
@PreAuthorize("hasRole('ADMIN')")
@Transactional
public class ModerationService {

    private final ReviewRepository reviews;
    private final PlaceRepository places;
    private final AuditService audit;

    public ModerationService(ReviewRepository reviews, PlaceRepository places, AuditService audit) {
        this.reviews = reviews;
        this.places = places;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminReviewResponse> list(ReviewStatus status, PageParams page) {
        return PageResponse.of(reviews.findForAdmin(status, page.sortedBy(ReviewService.NEWEST_FIRST)),
                AdminReviewResponse::from);
    }

    public AdminReviewResponse hide(Long adminId, Long reviewId, String reason) {
        Review review = findForUpdate(reviewId);
        if (review.isHidden()) {
            throw new ConflictException("This review is already hidden.");
        }
        AdminReviewResponse before = AdminReviewResponse.from(review);
        review.hide(adminId, reason);
        places.changeRating(review.getPlace().getId(), -review.getRating(), -1);
        return record(AuditAction.HIDE, before, review);
    }

    public AdminReviewResponse unhide(Long reviewId) {
        Review review = findForUpdate(reviewId);
        if (!review.isHidden()) {
            throw new ConflictException("This review is not hidden.");
        }
        AdminReviewResponse before = AdminReviewResponse.from(review);
        review.unhide();
        places.changeRating(review.getPlace().getId(), review.getRating(), 1);
        return record(AuditAction.UNHIDE, before, review);
    }

    private AdminReviewResponse record(AuditAction action, AdminReviewResponse before, Review review) {
        AdminReviewResponse after = AdminReviewResponse.from(review);
        audit.record(action, AuditEntity.REVIEW, review.getId(), before, after);
        return after;
    }

    private Review findForUpdate(Long reviewId) {
        return reviews.findByIdForUpdate(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("This review does not exist."));
    }
}
