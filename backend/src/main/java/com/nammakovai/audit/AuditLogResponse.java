package com.nammakovai.audit;

import java.time.Instant;
import tools.jackson.databind.JsonNode;

/** One line of the change log. actorId is null when the system itself made the change. */
public record AuditLogResponse(Long id, Long actorId, String actorName, AuditAction action, AuditEntity entityType,
        Long entityId, JsonNode before, JsonNode after, String requestId, String ipAddress, Instant createdAt) {
}
