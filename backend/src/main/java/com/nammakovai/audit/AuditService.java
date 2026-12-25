package com.nammakovai.audit;

import com.nammakovai.common.cache.PublicCache;
import com.nammakovai.common.dto.PageParams;
import com.nammakovai.common.dto.PageResponse;
import com.nammakovai.common.web.RequestIdFilter;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.security.web.authentication.WebAuthenticationDetails;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Writes down who changed what. There is no entity class for this table on purpose:
 * rows are only ever added and read, and the database blocks any change to them.
 */
@Service
public class AuditService {

    private final JdbcClient jdbc;
    private final JsonMapper json;
    private final PublicCache cache;

    public AuditService(JdbcClient jdbc, JsonMapper json, PublicCache cache) {
        this.jdbc = jdbc;
        this.json = json;
        this.cache = cache;
    }

    /**
     * Adds one entry. MANDATORY means: this only works inside the transaction that makes
     * the change. So both are saved or neither is, and there is never a change without
     * an entry.
     *
     * The actor is read from the login itself, so no caller can forget it or get it wrong.
     * For the same reason the cache is cleared here: every change by an admin or by the weekly map
     * check passes this method, so visitors never see the old version.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditAction action, AuditEntity entityType, Long entityId, Object before, Object after) {
        Authentication login = SecurityContextHolder.getContext().getAuthentication();
        Long actorId = login instanceof JwtAuthenticationToken token ? Long.valueOf(token.getName()) : null;
        String ipAddress = login != null && login.getDetails() instanceof WebAuthenticationDetails details
                ? details.getRemoteAddress()
                : null;

        jdbc.sql("""
                INSERT INTO audit_logs (actor_user_id, action, entity_type, entity_id,
                                        before_state, after_state, request_id, ip_address)
                VALUES (:actorId, :action, :entityType, :entityId,
                        CAST(:before AS jsonb), CAST(:after AS jsonb), :requestId, :ipAddress)
                """)
                .param("actorId", actorId)
                .param("action", action.name())
                .param("entityType", entityType.name())
                .param("entityId", entityId)
                .param("before", toJson(before))
                .param("after", toJson(after))
                .param("requestId", MDC.get(RequestIdFilter.MDC_KEY))
                .param("ipAddress", ipAddress)
                .update();
        cache.clearAfterCommit();
    }

    /** Newest first. Both filters are optional. */
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> find(AuditEntity entityType, Long entityId, PageParams page) {
        String filter = """
                WHERE (CAST(:entityType AS varchar) IS NULL OR a.entity_type = :entityType)
                  AND (CAST(:entityId AS bigint) IS NULL OR a.entity_id = :entityId)
                """;
        String type = entityType == null ? null : entityType.name();

        long total = jdbc.sql("SELECT count(*) FROM audit_logs a " + filter)
                .param("entityType", type).param("entityId", entityId)
                .query(Long.class).single();
        List<AuditLogResponse> items = jdbc.sql("""
                SELECT a.*, u.display_name AS actor_name
                FROM audit_logs a LEFT JOIN users u ON u.id = a.actor_user_id
                """ + filter + " ORDER BY a.created_at DESC, a.id DESC LIMIT :limit OFFSET :offset")
                .param("entityType", type).param("entityId", entityId)
                .param("limit", page.size()).param("offset", (long) page.page() * page.size())
                .query(this::toResponse).list();
        return new PageResponse<>(items, page.page(), page.size(), total, Math.ceilDiv((int) total, page.size()));
    }

    private AuditLogResponse toResponse(ResultSet row, int rowNumber) throws SQLException {
        return new AuditLogResponse(row.getLong("id"), row.getObject("actor_user_id", Long.class),
                row.getString("actor_name"), AuditAction.valueOf(row.getString("action")),
                AuditEntity.valueOf(row.getString("entity_type")), row.getLong("entity_id"),
                fromJson(row.getString("before_state")), fromJson(row.getString("after_state")),
                row.getString("request_id"), row.getString("ip_address"),
                row.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private String toJson(Object state) {
        return state == null ? null : json.writeValueAsString(state);
    }

    private JsonNode fromJson(String text) {
        return text == null ? null : json.readTree(text);
    }
}
