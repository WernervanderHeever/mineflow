package com.mineflow.common.events;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mineflow.common.web.CorrelationIdFilter;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Transactional outbox writer. Events are inserted in the same database transaction as the business
 * change (propagation MANDATORY enforces this) and published to RabbitMQ only after commit by
 * {@link OutboxRelay}, so a rolled-back change never emits an event and a committed change is never lost.
 */
@Component
public class DomainEventPublisher {

    public static final int EVENT_VERSION = 1;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public DomainEventPublisher(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public UUID publish(String eventType, UUID tenantId, String aggregateType, UUID aggregateId,
                        Map<String, Object> payload) {
        UUID eventId = UUID.randomUUID();
        Instant now = Instant.now();
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", eventId.toString());
        envelope.put("eventType", eventType);
        envelope.put("eventVersion", EVENT_VERSION);
        envelope.put("tenantId", tenantId == null ? null : tenantId.toString());
        envelope.put("aggregateType", aggregateType);
        envelope.put("aggregateId", aggregateId == null ? null : aggregateId.toString());
        envelope.put("correlationId", CorrelationIdFilter.current());
        envelope.put("occurredAt", now.toString());
        envelope.put("payload", payload == null ? Map.of() : payload);

        String json;
        try {
            json = objectMapper.writeValueAsString(envelope);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not serialise domain event " + eventType, e);
        }
        jdbc.update("""
                INSERT INTO outbox_events
                    (id, tenant_id, aggregate_type, aggregate_id, event_type, event_version, payload, status, attempts, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?::jsonb, 'PENDING', 0, ?)
                """, eventId, tenantId, aggregateType, aggregateId, eventType, EVENT_VERSION, json, Timestamp.from(now));
        return eventId;
    }
}
