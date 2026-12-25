package com.nammakovai.admin;

import com.nammakovai.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Admin: overview")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class AdminOverviewController {

    private final AdminOverviewService service;

    public AdminOverviewController(AdminOverviewService service) {
        this.service = service;
    }

    @GetMapping("/api/v1/admin/overview")
    @Operation(summary = "What waits for an administrator, and how the site is doing")
    public AdminOverview overview() {
        return service.load();
    }
}
