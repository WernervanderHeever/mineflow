package com.mineflow.reconciliation.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import com.mineflow.common.exception.InvalidStateTransitionException;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * The outcome of one three-way matching run for an invoice. Re-running supersedes the previous run.
 */
@Entity
@Table(name = "reconciliations")
public class Reconciliation {

    public enum Decision { APPROVE, REJECT }

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "invoice_id", nullable = false, updatable = false)
    private UUID invoiceId;

    @Column(name = "purchase_order_id", nullable = false, updatable = false)
    private UUID purchaseOrderId;

    @Column(name = "supplier_tenant_id", nullable = false, updatable = false)
    private UUID supplierTenantId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReconciliationStatus status;

    @Column(name = "performed_by", updatable = false)
    private UUID performedBy;

    @Column(name = "performed_at", nullable = false, updatable = false)
    private Instant performedAt;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "resolution_comment")
    private String resolutionComment;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "reconciliation", cascade = CascadeType.ALL)
    private List<ReconciliationDiscrepancy> discrepancies = new ArrayList<>();

    protected Reconciliation() {
    }

    public Reconciliation(UUID tenantId, UUID invoiceId, UUID purchaseOrderId, UUID supplierTenantId,
                          UUID performedBy, List<ThreeWayMatcher.Finding> findings) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.invoiceId = invoiceId;
        this.purchaseOrderId = purchaseOrderId;
        this.supplierTenantId = supplierTenantId;
        this.performedBy = performedBy;
        this.performedAt = Instant.now();
        for (ThreeWayMatcher.Finding finding : findings) {
            discrepancies.add(new ReconciliationDiscrepancy(this, finding));
        }
        this.status = findings.isEmpty() ? ReconciliationStatus.MATCHED : ReconciliationStatus.EXCEPTIONS;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public void supersede() {
        if (!status.isOpen()) {
            throw new InvalidStateTransitionException("Reconciliation", status, ReconciliationStatus.SUPERSEDED);
        }
        status = ReconciliationStatus.SUPERSEDED;
        discrepancies.forEach(d -> d.close(DiscrepancyStatus.SUPERSEDED));
    }

    public void resolve(Decision decision, UUID userId, String comment) {
        ReconciliationStatus target = decision == Decision.APPROVE
                ? ReconciliationStatus.RESOLVED_APPROVED : ReconciliationStatus.RESOLVED_REJECTED;
        if (!status.isOpen()) {
            throw new InvalidStateTransitionException("Reconciliation", status, target);
        }
        status = target;
        resolvedBy = userId;
        resolvedAt = Instant.now();
        resolutionComment = comment;
        DiscrepancyStatus outcome = decision == Decision.APPROVE ? DiscrepancyStatus.ACCEPTED : DiscrepancyStatus.REJECTED;
        discrepancies.forEach(d -> d.close(outcome));
    }

    public boolean isVisibleTo(UUID organisationId) {
        return tenantId.equals(organisationId) || supplierTenantId.equals(organisationId);
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getInvoiceId() {
        return invoiceId;
    }

    public UUID getPurchaseOrderId() {
        return purchaseOrderId;
    }

    public UUID getSupplierTenantId() {
        return supplierTenantId;
    }

    public ReconciliationStatus getStatus() {
        return status;
    }

    public UUID getPerformedBy() {
        return performedBy;
    }

    public Instant getPerformedAt() {
        return performedAt;
    }

    public UUID getResolvedBy() {
        return resolvedBy;
    }

    public Instant getResolvedAt() {
        return resolvedAt;
    }

    public String getResolutionComment() {
        return resolutionComment;
    }

    public List<ReconciliationDiscrepancy> getDiscrepancies() {
        return Collections.unmodifiableList(discrepancies);
    }
}
