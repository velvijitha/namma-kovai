package com.nammakovai.myplaces;

import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** What the website works out for one user: places they may like, and their last searches. */
@RestController
@RequestMapping("/api/v1/users/me")
@Tag(name = "For me")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class ForMeController {

    private final RecommendationService recommendations;
    private final SearchHistoryService searches;

    public ForMeController(RecommendationService recommendations, SearchHistoryService searches) {
        this.recommendations = recommendations;
        this.searches = searches;
    }

    @GetMapping("/recommendations")
    @Operation(summary = "Places I may like, from what I saved, opened and reviewed. Empty until there are three")
    public List<Recommendation> recommendations(@CurrentUserId Long userId) {
        return recommendations.list(userId);
    }

    @GetMapping("/searches")
    @Operation(summary = "My last searches, the newest first")
    public List<String> searches(@CurrentUserId Long userId) {
        return searches.list(userId);
    }

    @PostMapping("/searches")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remember a search")
    public void recordSearch(@CurrentUserId Long userId, @Valid @RequestBody SearchRequest request) {
        searches.record(userId, request.query());
    }

    @DeleteMapping("/searches")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Forget all my searches")
    public void clearSearches(@CurrentUserId Long userId) {
        searches.clear(userId);
    }
}
