package com.mineflow.delivery.domain;

import java.math.BigDecimal;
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
 * A shipment against a purchase order. tenantId is the receiving (customer) organisation.
 */
@Entity
@Table(name = "deliveries")
public class Delivery {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "purchase_order_id", nullable = false, updatable = false)
    private UUID purchaseOrderId;

    @Column(name = "supplier_tenant_id", nullable = false, updatable = false)
    private UUID supplierTenantId;

    @Column(name = "delivery_reference", nullable = false, updatable = false)
    private String deliveryReference;

    @Column(name = "expected_date")
    private Instant expectedDate;

    @Column(name = "dispatched_at")
    private Instant dispatchedAt;

    @Column(name = "actual_delivery_date")
    private Instant actualDeliveryDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DeliveryStatus status;

    private String carrier;

    private String notes;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "delivery", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<DeliveryItem> items = new ArrayList<>();

    protected Delivery() {
    }

    public Delivery(UUID tenantId, UUID purchaseOrderId, UUID supplierTenantId, String deliveryReference,
                    Instant expectedDate, String carrier, String notes) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.purchaseOrderId = purchaseOrderId;
        this.supplierTenantId = supplierTenantId;
        this.deliveryReference = deliveryReference;
        this.expectedDate = expectedDate;
        this.carrier = carrier;
        this.notes = notes;
        this.status = DeliveryStatus.PLANNED;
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

    public void addItem(UUID purchaseOrderItemId, BigDecimal quantity) {
        items.add(new DeliveryItem(this, purchaseOrderItemId, quantity));
    }

    public void dispatch(Instant when) {
        transitionTo(DeliveryStatus.DISPATCHED);
        dispatchedAt = when;
    }

    public void markDelivered(Instant when, boolean partial) {
        transitionTo(partial ? DeliveryStatus.PARTIALLY_DELIVERED : DeliveryStatus.DELIVERED);
        actualDeliveryDate = when;
    }

    public void markFailed(String reason) {
        transitionTo(DeliveryStatus.FAILED);
        notes = reason;
    }

    public void cancel(String reason) {
        transitionTo(DeliveryStatus.CANCELLED);
        notes = reason;
    }

    public boolean isVisibleTo(UUID organisationId) {
        return tenantId.equals(organisationId) || supplierTenantId.equals(organisationId);
    }

    private void transitionTo(DeliveryStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new InvalidStateTransitionException("Delivery", status, target);
        }
        status = target;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getPurchaseOrderId() {
        return purchaseOrderId;
    }

    public UUID getSupplierTenantId() {
        return supplierTenantId;
    }

    public String getDeliveryReference() {
        return deliveryReference;
    }

    public Instant getExpectedDate() {
        return expectedDate;
    }

    public Instant getDispatchedAt() {
        return dispatchedAt;
    }

    public Instant getActualDeliveryDate() {
        return actualDeliveryDate;
    }

    public DeliveryStatus getStatus() {
        return status;
    }

    public String getCarrier() {
        return carrier;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<DeliveryItem> getItems() {
        return Collections.unmodifiableList(items);
    }
}
