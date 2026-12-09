package com.mineflow.common.web;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.mineflow.common.config.MineflowProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Persists idempotency keys per tenant. A key is claimed atomically (INSERT ... ON CONFLICT DO NOTHING)
 * before the request runs, so concurrent duplicates are detected; the response is stored afterwards
 * and replayed for retries with the same key and payload.
 */
@Component
public class IdempotencyStore {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyStore.class);

    private final JdbcTemplate jdbc;
    private final MineflowProperties properties;

    public IdempotencyStore(JdbcTemplate jdbc, MineflowProperties properties) {
        this.jdbc = jdbc;
        this.properties = properties;
    }

    public sealed interface Outcome permits Claimed, Replay, InProgress, Mismatch {
    }

    public record Claimed() implements Outcome {
    }

    public record Replay(int status, String body, String contentType) implements Outcome {
    }

    public record InProgress() implements Outcome {
    }

    public record Mismatch() implements Outcome {
    }

    public Outcome claim(UUID tenantId, String key, String requestHash) {
        for (int attempt = 0; attempt < 2; attempt++) {
            Instant now = Instant.now();
            int inserted = jdbc.update("""
                    INSERT INTO idempotency_records
                        (id, tenant_id, idempotency_key, request_hash, status, created_at, expires_at)
                    VALUES (?, ?, ?, ?, 'IN_PROGRESS', ?, ?)
                    ON CONFLICT (tenant_id, idempotency_key) DO NOTHING
                    """, UUID.randomUUID(), tenantId, key, requestHash, Timestamp.from(now),
                    Timestamp.from(now.plus(properties.idempotency().ttl())));
            if (inserted == 1) {
                return new Claimed();
            }
            RowMapper<Outcome> mapper = (rs, rowNum) -> {
                if (rs.getTimestamp("expires_at").toInstant().isBefore(Instant.now())) {
                    return null;
                }
                if (!rs.getString("request_hash").equals(requestHash)) {
                    return new Mismatch();
                }
                if ("IN_PROGRESS".equals(rs.getString("status"))) {
                    return new InProgress();
                }
                return new Replay(rs.getInt("response_status"), rs.getString("response_body"),
                        rs.getString("response_content_type"));
            };
            List<Outcome> existing = jdbc.query("""
                    SELECT request_hash, status, response_status, response_body, response_content_type, expires_at
                    FROM idempotency_records WHERE tenant_id = ? AND idempotency_key = ?
                    """, mapper, tenantId, key);
            if (!existing.isEmpty() && existing.get(0) != null) {
                return existing.get(0);
            }
            // Expired (or concurrently deleted) record: remove it and try to claim again.
            jdbc.update("DELETE FROM idempotency_records WHERE tenant_id = ? AND idempotency_key = ? AND expires_at < now()",
                    tenantId, key);
        }
        return new InProgress();
    }

    public void complete(UUID tenantId, String key, int status, String body, String contentType) {
        jdbc.update("""
                UPDATE idempotency_records
                SET status = 'COMPLETED', response_status = ?, response_body = ?, response_content_type = ?
                WHERE tenant_id = ? AND idempotency_key = ?
                """, status, body, contentType, tenantId, key);
    }

    /** Releases a claim so the client can retry after a server-side failure. */
    public void release(UUID tenantId, String key) {
        jdbc.update("DELETE FROM idempotency_records WHERE tenant_id = ? AND idempotency_key = ?", tenantId, key);
    }

    @Scheduled(fixedDelayString = "PT1H", initialDelayString = "PT5M")
    public void purgeExpired() {
        int removed = jdbc.update("DELETE FROM idempotency_records WHERE expires_at < now()");
        if (removed > 0) {
            log.info("Purged {} expired idempotency records", removed);
        }
    }
}
