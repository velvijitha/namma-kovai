package com.nammakovai.osm;

import java.util.List;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nammakovai.common.exception.ConflictException;
import com.nammakovai.config.OpenApiConfig;
import com.nammakovai.osm.OsmSyncRun.Trigger;
import com.nammakovai.security.CurrentUserId;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;

/** Lets admins see what the weekly OpenStreetMap check did, and start one now. */
@RestController
@RequestMapping("/api/v1/admin/osm-sync")
@Tag(name = "Admin: OpenStreetMap check")
@SecurityRequirement(name = OpenApiConfig.BEARER)
@PreAuthorize("hasRole('ADMIN')")
public class OsmSyncController {

    private final OsmSyncService service;

    public OsmSyncController(OsmSyncService service) {
        this.service = service;
    }

    @GetMapping("/runs")
    @Operation(summary = "The last 10 checks, newest first, with the places added and the places gone from the map")
    public List<OsmSyncRun> runs() {
        return service.recentRuns();
    }

    @PostMapping("/runs")
    @Operation(summary = "Start a check now. It runs in the background for a few minutes; GET /runs shows the result")
    public ResponseEntity<Map<String, String>> start(@CurrentUserId Long adminId) {
        if (!service.start(Trigger.ADMIN, adminId)) {
            throw new ConflictException("A check is already running. Its result will appear under GET /runs.");
        }
        return ResponseEntity.accepted().body(Map.of("message",
                "Started. Asking OpenStreetMap takes a few minutes; the result will appear under GET /runs."));
    }
}
