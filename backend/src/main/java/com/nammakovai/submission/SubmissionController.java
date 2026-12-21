package com.nammakovai.submission;

import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.security.CurrentUserId;
import com.nammakovai.submission.dto.SubmissionRequest;
import com.nammakovai.submission.dto.SubmissionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Needs a login (the default rule in SecurityConfig), so every suggestion has an author. */
@RestController
@RequestMapping("/api/v1/submissions")
@Tag(name = "Suggestions")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class SubmissionController {

    private final SubmissionService service;

    public SubmissionController(SubmissionService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Suggest a correction or a new listing, with evidence we can check")
    public SubmissionResponse submit(@CurrentUserId Long userId, @Valid @RequestBody SubmissionRequest request) {
        return service.submit(userId, request);
    }

    @GetMapping("/mine")
    @Operation(summary = "Your suggestions and what happened to them, newest first")
    public List<SubmissionResponse> mine(@CurrentUserId Long userId) {
        return service.mine(userId);
    }
}
