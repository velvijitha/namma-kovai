package com.nammakovai.review;

import com.nammakovai.common.cache.PublicCache;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.common.exception.ConflictException;
import com.nammakovai.common.exception.ResourceNotFoundException;
import com.nammakovai.common.validation.Texts;
import com.nammakovai.place.PlaceRepository;
import com.nammakovai.place.PlaceStatus;
import com.nammakovai.review.dto.OwnReviewResponse;
import com.nammakovai.review.dto.ReviewRequest;
import com.nammakovai.review.dto.ReviewResponse;
import com.nammakovai.user.UserRepository;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reading and writing reviews. Each place remembers the sum and number of its ratings, so
 * lists need no extra counting. Every method here changes the review and those two numbers
 * in one transaction, so they always match.
 */
@Service
@Transactional
public class ReviewService {

    static final Sort NEWEST_FIRST = Sort.by("createdAt", "id").descending();

    private final ReviewRepository reviews;
    private final PlaceRepository places;
    private final UserRepository users;
    private final PublicCache cache;

    public ReviewService(ReviewRepository reviews, PlaceRepository places, UserRepository users, PublicCache cache) {
        this.reviews = reviews;
        this.places = places;
        this.users = users;
        this.cache = cache;
    }

    @Transactional(readOnly = true)
    public PageResponse<ReviewResponse> listForPlace(Long placeId, PageParams page) {
        checkPublic(placeId);
        return PageResponse.of(reviews.findByPlace_IdAndStatus(placeId, ReviewStatus.VISIBLE,
                page.sortedBy(NEWEST_FIRST)), ReviewResponse::from);
    }

    @Transactional(readOnly = true)
    public PageResponse<OwnReviewResponse> listOwn(Long userId, Long placeId, PageParams page) {
        return PageResponse.of(reviews.findOwn(userId, placeId, page.sortedBy(NEWEST_FIRST)),
                OwnReviewResponse::from);
    }

    /**
     * We do not ask "did this user already review it?" first. Two requests at the same
     * moment would both hear "no". The unique rule in the database is the only safe check;
     * GlobalExceptionHandler turns it into a friendly 409.
     */
    public OwnReviewResponse create(Long userId, Long placeId, ReviewRequest request) {
        checkPublic(placeId);
        Review review = new Review(places.getReferenceById(placeId), users.getReferenceById(userId));
        write(review, request);
        reviews.save(review);
        changeRating(placeId, request.rating(), 1);
        return OwnReviewResponse.from(review);
    }

    public OwnReviewResponse update(Long userId, Long reviewId, ReviewRequest request) {
        Review review = findOwnForUpdate(userId, reviewId);
        int difference = request.rating() - review.getRating();
        write(review, request);
        changeRating(review.getPlace().getId(), difference, 0);
        return OwnReviewResponse.from(review);
    }

    public void delete(Long userId, Long reviewId) {
        Review review = findOwnForUpdate(userId, reviewId);
        reviews.delete(review);
        changeRating(review.getPlace().getId(), -review.getRating(), -1);
    }

    /** The lists show the stars, so what the cache remembers is old from now on. */
    private void changeRating(Long placeId, int sumChange, int countChange) {
        places.changeRating(placeId, sumChange, countChange);
        cache.clearAfterCommit();
    }

    /** Reviews are plain text, so HTML tags are removed before saving. */
    private static void write(Review review, ReviewRequest request) {
        review.write(request.rating(), Texts.withoutHtml(request.title()), Texts.withoutHtml(request.body()));
    }

    /**
     * The ID in the address can be changed by anyone, so being logged in is not enough: the
     * review must belong to this user. Forgetting this check is one of the most common
     * security holes in web apps ("IDOR", insecure direct object reference).
     */
    private Review findOwnForUpdate(Long userId, Long reviewId) {
        Review review = reviews.findByIdForUpdate(reviewId)
                .orElseThrow(() -> new ResourceNotFoundException("This review does not exist."));
        if (!review.isWrittenBy(userId)) {
            throw new AccessDeniedException("Not the author of review " + reviewId);
        }
        // Otherwise the author could delete a hidden review and simply post it again.
        if (review.isHidden()) {
            throw new ConflictException("A moderator has hidden this review, so it cannot be changed.");
        }
        return review;
    }

    private void checkPublic(Long placeId) {
        if (!places.existsByIdAndStatus(placeId, PlaceStatus.ACTIVE)) {
            throw new ResourceNotFoundException("This place does not exist.");
        }
    }
}
