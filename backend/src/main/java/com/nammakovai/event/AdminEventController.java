package com.nammakovai.event;

import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.event.dto.AdminEventResponse;
import com.nammakovai.event.dto.EventRequest;
import com.nammakovai.security.CurrentUserId;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/events")
@Tag(name = "Admin: events")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class AdminEventController {

    private final AdminEventService service;

    public AdminEventController(AdminEventService service) {
        this.service = service;
    }

    @GetMapping
    @Operation(summary = "List all events, including drafts and archived ones")
    public PageResponse<AdminEventResponse> list(@RequestParam(required = false) EventStatus status,
            @Valid @ParameterObject PageParams page) {
        return service.list(status, page);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Load one event for editing")
    public AdminEventResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    @Operation(summary = "Add an event (starts as a draft)")
    public ResponseEntity<AdminEventResponse> create(@CurrentUserId Long adminId,
            @Valid @RequestBody EventRequest request) {
        AdminEventResponse event = service.create(adminId, request);
        return ResponseEntity.created(URI.create("/api/v1/admin/events/" + event.id())).body(event);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Edit an event")
    public AdminEventResponse update(@PathVariable Long id, @Valid @RequestBody EventRequest request) {
        return service.update(id, request);
    }

    @PostMapping("/{id}/publish")
    @Operation(summary = "Make a draft public, or bring back a postponed event")
    public AdminEventResponse publish(@PathVariable Long id) {
        return service.publish(id);
    }

    @PostMapping("/{id}/postpone")
    @Operation(summary = "Mark as postponed (stays visible)")
    public AdminEventResponse postpone(@PathVariable Long id) {
        return service.postpone(id);
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Mark as cancelled (stays visible)")
    public AdminEventResponse cancel(@PathVariable Long id) {
        return service.cancel(id);
    }

    @PostMapping("/{id}/archive")
    @Operation(summary = "Hide an event without losing anything")
    public AdminEventResponse archive(@PathVariable Long id) {
        return service.archive(id);
    }

    @PostMapping("/{id}/restore")
    @Operation(summary = "Bring an archived event back as a draft")
    public AdminEventResponse restore(@PathVariable Long id) {
        return service.restore(id);
    }
}
