package com.mineflow.integration.domain;

import java.time.Instant;
import java.util.UUID;

import com.mineflow.integration.domain.IntegrationEnums.RunOperation;
import com.mineflow.integration.domain.IntegrationEnums.RunStatus;
import com.mineflow.integration.domain.IntegrationEnums.RunTrigger;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * History of one integration execution (connection test, import or export), exposed as integration logs.
 */
@Entity
@Table(name = "integration_runs")
public class IntegrationRun {

    private static final int MAX_MESSAGE = 20_000;

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "integration_id", nullable = false, updatable = false)
    private UUID integrationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private RunOperation operation;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false, updatable = false)
    private RunTrigger triggerType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RunStatus status;

    @Column(name = "records_processed", nullable = false)
    private int recordsProcessed;

    @Column(name = "records_succeeded", nullable = false)
    private int recordsSucceeded;

    @Column(name = "records_skipped", nullable = false)
    private int recordsSkipped;

    @Column(name = "records_failed", nullable = false)
    private int recordsFailed;

    @Column(columnDefinition = "text")
    private String message;

    @Version
    private Long version;

    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    protected IntegrationRun() {
    }

    public IntegrationRun(UUID tenantId, UUID integrationId, RunOperation operation, RunTrigger triggerType) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.integrationId = integrationId;
        this.operation = operation;
        this.triggerType = triggerType;
        this.status = RunStatus.RUNNING;
        this.startedAt = Instant.now();
    }

    public void finish(int processed, int succeeded, int skipped, int failed, String message) {
        this.recordsProcessed = processed;
        this.recordsSucceeded = succeeded;
        this.recordsSkipped = skipped;
        this.recordsFailed = failed;
        this.message = message == null || message.length() <= MAX_MESSAGE ? message : message.substring(0, MAX_MESSAGE);
        this.finishedAt = Instant.now();
        if (failed == 0) {
            this.status = RunStatus.SUCCEEDED;
        } else if (succeeded + skipped > 0) {
            this.status = RunStatus.PARTIAL;
        } else {
            this.status = RunStatus.FAILED;
        }
    }

    public void fail(String message) {
        finish(recordsProcessed, recordsSucceeded, recordsSkipped, Math.max(1, recordsFailed), message);
        this.status = RunStatus.FAILED;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getIntegrationId() {
        return integrationId;
    }

    public RunOperation getOperation() {
        return operation;
    }

    public RunTrigger getTriggerType() {
        return triggerType;
    }

    public RunStatus getStatus() {
        return status;
    }

    public int getRecordsProcessed() {
        return recordsProcessed;
    }

    public int getRecordsSucceeded() {
        return recordsSucceeded;
    }

    public int getRecordsSkipped() {
        return recordsSkipped;
    }

    public int getRecordsFailed() {
        return recordsFailed;
    }

    public String getMessage() {
        return message;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }
}
