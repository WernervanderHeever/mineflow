package com.mineflow.reconciliation.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.mineflow.common.util.Money;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Matching tolerances for one customer organisation. Defaults are strict and automatic approval is off:
 * invoices are only approved automatically when a finance manager has explicitly enabled it.
 */
@Entity
@Table(name = "reconciliation_settings")
public class ReconciliationSettings {

    @Id
    @Column(name = "tenant_id")
    private UUID tenantId;

    @Column(name = "price_tolerance_percent", nullable = false, precision = 9, scale = 4)
    private BigDecimal priceTolerancePercent;

    @Column(name = "quantity_tolerance_percent", nullable = false, precision = 9, scale = 4)
    private BigDecimal quantityTolerancePercent;

    @Column(name = "amount_tolerance", nullable = false, precision = 19, scale = 4)
    private BigDecimal amountTolerance;

    @Column(name = "auto_approve_matched", nullable = false)
    private boolean autoApproveMatched;

    @Version
    private Long version;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ReconciliationSettings() {
    }

    public static ReconciliationSettings defaultsFor(UUID tenantId) {
        ReconciliationSettings settings = new ReconciliationSettings();
        settings.tenantId = tenantId;
        settings.priceTolerancePercent = Money.zero();
        settings.quantityTolerancePercent = Money.zero();
        settings.amountTolerance = Money.zero();
        settings.autoApproveMatched = false;
        return settings;
    }

    @PrePersist
    @PreUpdate
    void touch() {
        updatedAt = Instant.now();
    }

    public void update(BigDecimal pricePercent, BigDecimal quantityPercent, BigDecimal amount, boolean autoApprove) {
        this.priceTolerancePercent = Money.scale(pricePercent);
        this.quantityTolerancePercent = Money.scale(quantityPercent);
        this.amountTolerance = Money.scale(amount);
        this.autoApproveMatched = autoApprove;
    }

    public ThreeWayMatcher.Tolerances toTolerances() {
        return new ThreeWayMatcher.Tolerances(priceTolerancePercent, quantityTolerancePercent, amountTolerance);
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public BigDecimal getPriceTolerancePercent() {
        return priceTolerancePercent;
    }

    public BigDecimal getQuantityTolerancePercent() {
        return quantityTolerancePercent;
    }

    public BigDecimal getAmountTolerance() {
        return amountTolerance;
    }

    public boolean isAutoApproveMatched() {
        return autoApproveMatched;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
