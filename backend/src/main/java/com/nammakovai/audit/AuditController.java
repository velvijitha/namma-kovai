package com.nammakovai.audit;

import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Admin: change log")
@SecurityRequirement(name = OpenApiConfig.BEARER)
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/api/v1/admin/audit-logs")
    @Operation(summary = "Who changed what, newest first")
    public PageResponse<AuditLogResponse> list(
            @RequestParam(required = false) AuditEntity entityType,
            @RequestParam(required = false) Long entityId,
            @Valid @ParameterObject PageParams page) {
        return auditService.find(entityType, entityId, page);
    }
}
