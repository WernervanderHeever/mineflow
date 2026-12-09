package com.mineflow.reconciliation.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "reconciliation_discrepancies")
public class ReconciliationDiscrepancy {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reconciliation_id", nullable = false, updatable = false)
    private Reconciliation reconciliation;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private DiscrepancyType type;

    @Column(name = "line_reference", updatable = false)
    private String lineReference;

    @Column(name = "expected_value", updatable = false)
    private String expectedValue;

    @Column(name = "actual_value", updatable = false)
    private String actualValue;

    @Column(nullable = false, updatable = false)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DiscrepancyStatus status;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ReconciliationDiscrepancy() {
    }

    ReconciliationDiscrepancy(Reconciliation reconciliation, ThreeWayMatcher.Finding finding) {
        this.id = UUID.randomUUID();
        this.reconciliation = reconciliation;
        this.tenantId = reconciliation.getTenantId();
        this.type = finding.type();
        this.lineReference = finding.lineReference();
        this.expectedValue = truncate(finding.expected());
        this.actualValue = truncate(finding.actual());
        this.message = finding.message();
        this.status = DiscrepancyStatus.OPEN;
    }

    private static String truncate(String value) {
        return value == null || value.length() <= 255 ? value : value.substring(0, 255);
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    void close(DiscrepancyStatus outcome) {
        if (status == DiscrepancyStatus.OPEN) {
            status = outcome;
        }
    }

    public UUID getId() {
        return id;
    }

    public Reconciliation getReconciliation() {
        return reconciliation;
    }

    public DiscrepancyType getType() {
        return type;
    }

    public String getLineReference() {
        return lineReference;
    }

    public String getExpectedValue() {
        return expectedValue;
    }

    public String getActualValue() {
        return actualValue;
    }

    public String getMessage() {
        return message;
    }

    public DiscrepancyStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
