package com.mineflow.inventory.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import com.mineflow.common.persistence.AssignedIdEntity;

import org.hibernate.annotations.Immutable;

/**
 * A confirmed goods-received record (GRN). Immutable once written: Hibernate never issues updates
 * and the database rejects UPDATE/DELETE. Corrections are recorded as new receipts.
 */
@Entity
@Immutable
@Table(name = "goods_received")
public class GoodsReceived extends AssignedIdEntity {

    public static final String STATUS_CONFIRMED = "CONFIRMED";

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "purchase_order_id", nullable = false, updatable = false)
    private UUID purchaseOrderId;

    @Column(name = "delivery_id", updatable = false)
    private UUID deliveryId;

    @Column(name = "supplier_tenant_id", nullable = false, updatable = false)
    private UUID supplierTenantId;

    @Column(name = "receipt_reference", nullable = false, updatable = false)
    private String receiptReference;

    @Column(name = "received_by", nullable = false, updatable = false)
    private UUID receivedBy;

    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;

    @Column(nullable = false, updatable = false)
    private String status;

    @Column(updatable = false)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @OneToMany(mappedBy = "goodsReceived", cascade = CascadeType.PERSIST)
    private List<GoodsReceivedItem> items = new ArrayList<>();

    protected GoodsReceived() {
    }

    public GoodsReceived(UUID tenantId, UUID purchaseOrderId, UUID deliveryId, UUID supplierTenantId,
                         String receiptReference, UUID receivedBy, Instant receivedAt, String notes) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.purchaseOrderId = purchaseOrderId;
        this.deliveryId = deliveryId;
        this.supplierTenantId = supplierTenantId;
        this.receiptReference = receiptReference;
        this.receivedBy = receivedBy;
        this.receivedAt = receivedAt;
        this.notes = notes;
        this.status = STATUS_CONFIRMED;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public void addItem(UUID purchaseOrderItemId, BigDecimal expected, BigDecimal received, BigDecimal rejected,
                        String rejectionReason) {
        items.add(new GoodsReceivedItem(this, purchaseOrderItemId, expected, received, rejected, rejectionReason));
    }

    @Override
    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getPurchaseOrderId() {
        return purchaseOrderId;
    }

    public UUID getDeliveryId() {
        return deliveryId;
    }

    public UUID getSupplierTenantId() {
        return supplierTenantId;
    }

    public String getReceiptReference() {
        return receiptReference;
    }

    public UUID getReceivedBy() {
        return receivedBy;
    }

    public Instant getReceivedAt() {
        return receivedAt;
    }

    public String getStatus() {
        return status;
    }

    public String getNotes() {
        return notes;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public List<GoodsReceivedItem> getItems() {
        return Collections.unmodifiableList(items);
    }
}
