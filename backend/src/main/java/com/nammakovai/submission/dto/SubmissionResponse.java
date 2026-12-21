package com.nammakovai.submission.dto;

import com.nammakovai.event.dto.PlaceRef;
import com.nammakovai.submission.Submission;
import com.nammakovai.submission.SubmissionStatus;
import com.nammakovai.submission.SubmissionType;
import java.time.Instant;

/**
 * One suggestion, for its author and for administrators.
 *
 * @param place     the place it is about (corrections), if still public
 * @param eventSlug the event it is about (event corrections)
 * @param userId    who sent it; only filled in for administrators
 */
public record SubmissionResponse(Long id, SubmissionType type, SubmissionStatus status, PlaceRef place,
        String eventSlug, String eventTitle, SubmissionPayload details, String reviewerNote, Instant createdAt,
        Instant reviewedAt, Long userId) {

    public static SubmissionResponse from(Submission submission, SubmissionPayload details, boolean forAdmin) {
        var event = submission.getTargetEvent();
        return new SubmissionResponse(submission.getId(), submission.getType(), submission.getStatus(),
                PlaceRef.from(submission.getTargetPlace()), event == null ? null : event.getSlug(),
                event == null ? null : event.getTitle(), details, submission.getReviewerNote(),
                submission.getCreatedAt(), submission.getReviewedAt(), forAdmin ? submission.getUserId() : null);
    }
}
