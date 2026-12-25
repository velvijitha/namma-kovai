package com.nammakovai.place;

import com.nammakovai.category.Section;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.place.dto.AdminPlaceResponse;
import com.nammakovai.place.dto.AdminPlaceRow;
import com.nammakovai.place.dto.DestinationRequest;
import com.nammakovai.place.dto.ListingRequest;
import com.nammakovai.place.dto.OpeningHours;
import com.nammakovai.place.dto.RestaurantRequest;
import com.nammakovai.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.net.URI;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin: places")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class AdminPlaceController {

    private final AdminPlaceService service;

    public AdminPlaceController(AdminPlaceService service) {
        this.service = service;
    }

    @GetMapping("/places")
    @Operation(summary = "List all places, including drafts and archived ones. All filters are optional")
    public PageResponse<AdminPlaceRow> list(
            @RequestParam(required = false) PlaceStatus status,
            @RequestParam(required = false) VerificationStatus verification,
            @RequestParam(required = false) Section section,
            @RequestParam(required = false) @Size(max = 60) String q,
            @Valid @ParameterObject PageParams page) {
        return service.list(status, verification, section, q, page);
    }

    @GetMapping("/places/{id}")
    @Operation(summary = "Load one place for editing")
    public AdminPlaceResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping("/destinations")
    @Operation(summary = "Add a destination (starts as a draft)")
    public ResponseEntity<AdminPlaceResponse> createDestination(
            @CurrentUserId Long adminId, @Valid @RequestBody DestinationRequest request) {
        return created(service.createDestination(adminId, request));
    }

    @PutMapping("/destinations/{id}")
    @Operation(summary = "Edit a destination")
    public AdminPlaceResponse updateDestination(
            @PathVariable Long id, @Valid @RequestBody DestinationRequest request) {
        return service.updateDestination(id, request);
    }

    @PostMapping("/restaurants")
    @Operation(summary = "Add a restaurant, cafe or food stall (starts as a draft)")
    public ResponseEntity<AdminPlaceResponse> createRestaurant(
            @CurrentUserId Long adminId, @Valid @RequestBody RestaurantRequest request) {
        return created(service.createRestaurant(adminId, request));
    }

    @PutMapping("/restaurants/{id}")
    @Operation(summary = "Edit a restaurant, cafe or food stall")
    public AdminPlaceResponse updateRestaurant(@PathVariable Long id, @Valid @RequestBody RestaurantRequest request) {
        return service.updateRestaurant(id, request);
    }

    @PostMapping("/listings")
    @Operation(summary = "Add a hotel, college, hospital, cinema, sports venue, transport hub or service (draft)")
    public ResponseEntity<AdminPlaceResponse> createListing(
            @CurrentUserId Long adminId, @Valid @RequestBody ListingRequest request) {
        return created(service.createListing(adminId, request));
    }

    @PutMapping("/listings/{id}")
    @Operation(summary = "Edit a listing")
    public AdminPlaceResponse updateListing(@PathVariable Long id, @Valid @RequestBody ListingRequest request) {
        return service.updateListing(id, request);
    }

    @PutMapping("/places/{id}/opening-hours")
    @Operation(summary = "Replace the opening hours")
    public AdminPlaceResponse setOpeningHours(@PathVariable Long id, @Valid @RequestBody OpeningHours hours) {
        return service.setOpeningHours(id, hours);
    }

    @DeleteMapping("/places/{id}/opening-hours")
    @Operation(summary = "Remove the opening hours (shown as \"not verified\")")
    public AdminPlaceResponse removeOpeningHours(@PathVariable Long id) {
        return service.removeOpeningHours(id);
    }

    @PostMapping("/places/{id}/publish")
    @Operation(summary = "Make a draft public")
    public AdminPlaceResponse publish(@PathVariable Long id) {
        return service.publish(id);
    }

    @PostMapping("/places/{id}/archive")
    @Operation(summary = "Hide a place without losing anything")
    public AdminPlaceResponse archive(@PathVariable Long id) {
        return service.archive(id);
    }

    @PostMapping("/places/{id}/restore")
    @Operation(summary = "Bring an archived place back as a draft")
    public AdminPlaceResponse restore(@PathVariable Long id) {
        return service.restore(id);
    }

    private static ResponseEntity<AdminPlaceResponse> created(AdminPlaceResponse place) {
        return ResponseEntity.created(URI.create("/api/v1/admin/places/" + place.id())).body(place);
    }
}
