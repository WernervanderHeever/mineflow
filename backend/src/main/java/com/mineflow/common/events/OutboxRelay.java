package com.mineflow.common.events;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import com.mineflow.common.config.MineflowProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Polls the outbox and publishes pending events to RabbitMQ. Rows are locked with
 * FOR UPDATE SKIP LOCKED so several application instances can relay concurrently without
 * double-publishing the same batch. Delivery is at-least-once; consumers are idempotent.
 */
@Component
@ConditionalOnProperty(prefix = "mineflow.outbox", name = "relay-enabled", havingValue = "true", matchIfMissing = true)
public class OutboxRelay {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelay.class);

    private final JdbcTemplate jdbc;
    private final RabbitTemplate rabbitTemplate;
    private final MineflowProperties properties;

    public OutboxRelay(JdbcTemplate jdbc, RabbitTemplate rabbitTemplate, MineflowProperties properties) {
        this.jdbc = jdbc;
        this.rabbitTemplate = rabbitTemplate;
        this.properties = properties;
    }

    private record PendingEvent(UUID id, String eventType, String payload, int attempts) {
    }

    @Scheduled(fixedDelayString = "${mineflow.outbox.poll-interval:PT1S}")
    @Transactional
    public void publishPending() {
        List<PendingEvent> batch = jdbc.query("""
                SELECT id, event_type, payload::text AS payload, attempts
                FROM outbox_events
                WHERE status = 'PENDING' AND (next_attempt_at IS NULL OR next_attempt_at <= now())
                ORDER BY created_at
                LIMIT ?
                FOR UPDATE SKIP LOCKED
                """, (rs, rowNum) -> new PendingEvent(
                rs.getObject("id", UUID.class),
                rs.getString("event_type"),
                rs.getString("payload"),
                rs.getInt("attempts")), properties.outbox().batchSize());

        for (PendingEvent event : batch) {
            try {
                Message message = MessageBuilder.withBody(event.payload().getBytes(StandardCharsets.UTF_8))
                        .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                        .setMessageId(event.id().toString())
                        .setType(event.eventType())
                        .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                        .build();
                rabbitTemplate.send(properties.outbox().exchange(), event.eventType(), message);
                jdbc.update("""
                        UPDATE outbox_events SET status = 'PUBLISHED', published_at = now(), attempts = attempts + 1,
                            last_error = NULL
                        WHERE id = ?
                        """, event.id());
            } catch (AmqpException ex) {
                int attempts = event.attempts() + 1;
                boolean exhausted = attempts >= properties.outbox().maxAttempts();
                int backoffSeconds = (int) Math.min(300, Math.pow(2, attempts));
                String error = ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
                jdbc.update("""
                        UPDATE outbox_events
                        SET attempts = ?, status = ?, last_error = ?, next_attempt_at = now() + (? * interval '1 second')
                        WHERE id = ?
                        """, attempts, exhausted ? "FAILED" : "PENDING",
                        error.length() > 1000 ? error.substring(0, 1000) : error, backoffSeconds, event.id());
                log.warn("Failed to publish outbox event {} ({}), attempt {}{}", event.id(), event.eventType(), attempts,
                        exhausted ? " - giving up, marked FAILED" : "");
                // Broker is probably unavailable; stop this cycle and retry later.
                break;
            }
        }
    }
}
