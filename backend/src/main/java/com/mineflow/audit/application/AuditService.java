package com.mineflow.audit.application;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mineflow.common.response.PageResponse;
import com.mineflow.common.security.CurrentUser;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.web.CorrelationIdFilter;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Append-only business event history. Rows are written in the same transaction as the change they
 * describe; the database rejects UPDATE/DELETE on audit_events (see migration V5).
 */
@Service
public class AuditService {

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AuditService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public record AuditEventView(UUID id, UUID tenantId, UUID actorTenantId, UUID actorUserId, String entityType,
                                 UUID entityId, String action, JsonNode oldValues, JsonNode newValues,
                                 String correlationId, Instant createdAt) {
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID ownerTenantId, String entityType, UUID entityId, String action,
                       Map<String, Object> oldValues, Map<String, Object> newValues) {
        Optional<CurrentUser> actor = SecurityUtils.findCurrentUser();
        jdbc.update("""
                INSERT INTO audit_events (id, tenant_id, actor_tenant_id, actor_user_id, entity_type, entity_id, action,
                                          old_values, new_values, correlation_id, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?::jsonb, ?, ?)
                """,
                UUID.randomUUID(), ownerTenantId,
                actor.map(CurrentUser::tenantId).orElse(null),
                actor.map(CurrentUser::userId).orElse(null),
                entityType, entityId, action, toJson(oldValues), toJson(newValues),
                CorrelationIdFilter.current(), Timestamp.from(Instant.now()));
    }

    @Transactional(readOnly = true)
    public PageResponse<AuditEventView> search(String entityType, UUID entityId, int page, int size) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        int safeSize = Math.min(200, Math.max(1, size));
        int safePage = Math.max(0, page);

        StringBuilder where = new StringBuilder(" WHERE (tenant_id = ? OR actor_tenant_id = ?)");
        List<Object> args = new ArrayList<>(List.of(tenantId, tenantId));
        if (entityType != null && !entityType.isBlank()) {
            where.append(" AND entity_type = ?");
            args.add(entityType);
        }
        if (entityId != null) {
            where.append(" AND entity_id = ?");
            args.add(entityId);
        }
        Long total = jdbc.queryForObject("SELECT count(*) FROM audit_events" + where, Long.class, args.toArray());

        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(safeSize);
        pageArgs.add((long) safePage * safeSize);
        List<AuditEventView> rows = jdbc.query("""
                SELECT id, tenant_id, actor_tenant_id, actor_user_id, entity_type, entity_id, action,
                       old_values::text AS old_values, new_values::text AS new_values, correlation_id, created_at
                FROM audit_events""" + where + " ORDER BY created_at DESC, id LIMIT ? OFFSET ?",
                (rs, rowNum) -> new AuditEventView(
                        rs.getObject("id", UUID.class),
                        rs.getObject("tenant_id", UUID.class),
                        rs.getObject("actor_tenant_id", UUID.class),
                        rs.getObject("actor_user_id", UUID.class),
                        rs.getString("entity_type"),
                        rs.getObject("entity_id", UUID.class),
                        rs.getString("action"),
                        readJson(rs.getString("old_values")),
                        readJson(rs.getString("new_values")),
                        rs.getString("correlation_id"),
                        rs.getTimestamp("created_at").toInstant()),
                pageArgs.toArray());
        long totalElements = total == null ? 0 : total;
        int totalPages = (int) ((totalElements + safeSize - 1) / safeSize);
        return new PageResponse<>(rows, safePage, safeSize, totalElements, totalPages);
    }

    private String toJson(Map<String, Object> values) {
        if (values == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(values);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise audit values", e);
        }
    }

    private JsonNode readJson(String json) {
        if (json == null) {
            return null;
        }
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException e) {
            return null;
        }
    }
}
