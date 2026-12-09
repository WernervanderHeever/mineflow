package com.mineflow.tenant.domain;

import java.time.Instant;
import java.util.UUID;

import com.mineflow.common.exception.InvalidStateTransitionException;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * An authorised commercial relationship between a customer organisation and a supplier organisation.
 * Cross-tenant data sharing (purchase orders, deliveries, invoices) is only allowed while ACTIVE.
 */
@Entity
@Table(name = "supplier_relationships")
public class SupplierRelationship {

    @Id
    private UUID id;

    @Column(name = "customer_tenant_id", nullable = false, updatable = false)
    private UUID customerTenantId;

    @Column(name = "supplier_tenant_id", nullable = false, updatable = false)
    private UUID supplierTenantId;

    /** The customer's own vendor code for this supplier (used to resolve suppliers in ERP imports). */
    @Column(name = "supplier_code")
    private String supplierCode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RelationshipStatus status;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected SupplierRelationship() {
    }

    public SupplierRelationship(UUID customerTenantId, UUID supplierTenantId, String supplierCode) {
        this.id = UUID.randomUUID();
        this.customerTenantId = customerTenantId;
        this.supplierTenantId = supplierTenantId;
        this.supplierCode = supplierCode;
        this.status = RelationshipStatus.PENDING;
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

    public void accept() {
        if (status != RelationshipStatus.PENDING && status != RelationshipStatus.SUSPENDED) {
            throw new InvalidStateTransitionException("Supplier relationship", status, RelationshipStatus.ACTIVE);
        }
        status = RelationshipStatus.ACTIVE;
    }

    public void suspend() {
        if (status != RelationshipStatus.ACTIVE && status != RelationshipStatus.PENDING) {
            throw new InvalidStateTransitionException("Supplier relationship", status, RelationshipStatus.SUSPENDED);
        }
        status = RelationshipStatus.SUSPENDED;
    }

    public boolean isActive() {
        return status == RelationshipStatus.ACTIVE;
    }

    public UUID getId() {
        return id;
    }

    public UUID getCustomerTenantId() {
        return customerTenantId;
    }

    public UUID getSupplierTenantId() {
        return supplierTenantId;
    }

    public String getSupplierCode() {
        return supplierCode;
    }

    public RelationshipStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
