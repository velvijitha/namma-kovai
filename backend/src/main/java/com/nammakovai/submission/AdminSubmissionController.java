package com.nammakovai.submission;

import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.security.CurrentUserId;
import com.nammakovai.submission.dto.ReviewDecision;
import com.nammakovai.submission.dto.SubmissionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/submissions")
@Tag(name = "Admin: suggestions")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class AdminSubmissionController {

    private final SubmissionService service;

    public AdminSubmissionController(SubmissionService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "The review queue (PENDING by default), oldest first")
    public PageResponse<SubmissionResponse> list(@RequestParam(required = false) SubmissionStatus status,
            @Valid @ParameterObject PageParams page) {
        return service.listForReview(status, page);
    }

    @GetMapping("/{id}")
    @Operation(summary = "One suggestion, for example to fill in the form for a new listing")
    public SubmissionResponse get(@PathVariable Long id) {
        return service.getForReview(id);
    }

    @PostMapping("/{id}/approve")
    @Operation(summary = "Mark as approved, after you have edited the listing yourself")
    public SubmissionResponse approve(@PathVariable Long id, @CurrentUserId Long adminId,
            @Valid @RequestBody(required = false) ReviewDecision decision) {
        return service.review(id, adminId, SubmissionStatus.APPROVED, decision == null ? new ReviewDecision(null)
                : decision);
    }

    @PostMapping("/{id}/reject")
    @Operation(summary = "Reject, with a short note for the visitor")
    public SubmissionResponse reject(@PathVariable Long id, @CurrentUserId Long adminId,
            @Valid @RequestBody(required = false) ReviewDecision decision) {
        return service.review(id, adminId, SubmissionStatus.REJECTED, decision == null ? new ReviewDecision(null)
                : decision);
    }
}
