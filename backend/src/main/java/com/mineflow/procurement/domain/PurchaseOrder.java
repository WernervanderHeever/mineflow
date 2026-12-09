package com.mineflow.procurement.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mineflow.common.exception.BusinessRuleException;
import com.mineflow.common.exception.InvalidStateTransitionException;
import com.mineflow.common.util.Money;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Purchase order aggregate. tenantId is the issuing (customer) organisation; supplierTenantId is the
 * supplier organisation. All state changes go through explicit transition methods.
 */
@Entity
@Table(name = "purchase_orders")
public class PurchaseOrder {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "supplier_tenant_id", nullable = false)
    private UUID supplierTenantId;

    @Column(name = "source_system", nullable = false, updatable = false)
    private String sourceSystem;

    @Column(name = "external_reference", updatable = false)
    private String externalReference;

    @Column(name = "order_number", nullable = false)
    private String orderNumber;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @Column(name = "currency_code", nullable = false)
    private String currencyCode;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal subtotal;

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount;

    @Column(name = "total_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PurchaseOrderStatus status;

    @Column(name = "supplier_reference")
    private String supplierReference;

    @Column(name = "estimated_delivery_date")
    private LocalDate estimatedDeliveryDate;

    @Column(name = "supplier_comments")
    private String supplierComments;

    @Column(name = "status_reason")
    private String statusReason;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNumber ASC")
    private List<PurchaseOrderItem> items = new ArrayList<>();

    protected PurchaseOrder() {
    }

    public PurchaseOrder(UUID tenantId, UUID supplierTenantId, String sourceSystem, String externalReference,
                         String orderNumber, LocalDate orderDate, String currencyCode, UUID createdBy) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.supplierTenantId = supplierTenantId;
        this.sourceSystem = sourceSystem;
        this.externalReference = externalReference;
        this.orderNumber = orderNumber;
        this.orderDate = orderDate;
        this.currencyCode = currencyCode;
        this.createdBy = createdBy;
        this.status = PurchaseOrderStatus.DRAFT;
        this.subtotal = Money.zero();
        this.taxAmount = Money.zero();
        this.totalAmount = Money.zero();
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

    // ---- Draft editing ---------------------------------------------------------------------

    public PurchaseOrderItem addItem(int lineNumber, String itemCode, String description, BigDecimal quantity,
                                     String unitOfMeasure, BigDecimal unitPrice, BigDecimal taxRate) {
        requireStatus(PurchaseOrderStatus.DRAFT, "add lines to");
        if (items.stream().anyMatch(item -> item.getLineNumber() == lineNumber)) {
            throw new BusinessRuleException("duplicate-line-number", "Line number " + lineNumber + " is used twice.");
        }
        PurchaseOrderItem item = new PurchaseOrderItem(this, lineNumber, itemCode, description, quantity,
                unitOfMeasure, unitPrice, taxRate);
        items.add(item);
        recalculateTotals();
        return item;
    }

    public void clearItems() {
        requireStatus(PurchaseOrderStatus.DRAFT, "edit");
        items.clear();
        recalculateTotals();
    }

    public void updateHeader(UUID supplierTenantId, String orderNumber, LocalDate orderDate, String currencyCode) {
        requireStatus(PurchaseOrderStatus.DRAFT, "edit");
        this.supplierTenantId = supplierTenantId;
        this.orderNumber = orderNumber;
        this.orderDate = orderDate;
        this.currencyCode = currencyCode;
    }

    private void recalculateTotals() {
        BigDecimal net = BigDecimal.ZERO;
        BigDecimal tax = BigDecimal.ZERO;
        for (PurchaseOrderItem item : items) {
            net = net.add(item.getLineTotal());
            tax = tax.add(item.getTaxAmount());
        }
        subtotal = Money.scale(net);
        taxAmount = Money.scale(tax);
        totalAmount = Money.scale(net.add(tax));
    }

    // ---- Lifecycle ---------------------------------------------------------------------------

    public void submit() {
        if (items.isEmpty()) {
            throw new BusinessRuleException("empty-order", "A purchase order needs at least one line before submission.");
        }
        transitionTo(PurchaseOrderStatus.SUBMITTED);
    }

    public void acknowledge(String supplierReference, LocalDate estimatedDeliveryDate, String comments) {
        transitionTo(PurchaseOrderStatus.ACKNOWLEDGED);
        this.supplierReference = supplierReference;
        this.estimatedDeliveryDate = estimatedDeliveryDate;
        this.supplierComments = comments;
    }

    public void reject(String reason) {
        transitionTo(PurchaseOrderStatus.REJECTED);
        this.statusReason = reason;
        this.supplierComments = reason;
    }

    public void cancel(String reason) {
        if (hasReceipts()) {
            throw new BusinessRuleException("order-has-receipts",
                    "Goods have already been received against this order; close it instead of cancelling.");
        }
        transitionTo(PurchaseOrderStatus.CANCELLED);
        this.statusReason = reason;
    }

    public void close(String reason) {
        transitionTo(PurchaseOrderStatus.CLOSED);
        this.statusReason = reason;
    }

    /**
     * Applies an accepted/rejected receipt to one line. Call {@link #refreshReceiptStatus()} after
     * applying all lines of a goods-received record.
     */
    public void applyReceipt(UUID itemId, BigDecimal accepted, BigDecimal rejected) {
        if (!status.acceptsDeliveries()) {
            throw new BusinessRuleException("order-not-open",
                    "Goods cannot be received against an order in status " + status + ".");
        }
        PurchaseOrderItem item = findItem(itemId).orElseThrow(() -> new BusinessRuleException("unknown-order-line",
                "Line " + itemId + " does not belong to purchase order " + orderNumber + "."));
        item.recordReceipt(accepted, rejected);
    }

    public void refreshReceiptStatus() {
        boolean allReceived = !items.isEmpty() && items.stream().allMatch(PurchaseOrderItem::isFullyReceived);
        boolean anyReceived = items.stream().anyMatch(item -> item.getQuantityReceived().signum() > 0);
        PurchaseOrderStatus target = allReceived ? PurchaseOrderStatus.FULLY_RECEIVED
                : anyReceived ? PurchaseOrderStatus.PARTIALLY_RECEIVED : status;
        if (target != status) {
            transitionTo(target);
        }
    }

    public boolean hasReceipts() {
        return items.stream().anyMatch(item -> item.getQuantityReceived().signum() > 0
                || item.getQuantityRejected().signum() > 0);
    }

    public Optional<PurchaseOrderItem> findItem(UUID itemId) {
        return items.stream().filter(item -> item.getId().equals(itemId)).findFirst();
    }

    public boolean isVisibleTo(UUID organisationId) {
        return tenantId.equals(organisationId)
                || (supplierTenantId.equals(organisationId) && status != PurchaseOrderStatus.DRAFT);
    }

    private void transitionTo(PurchaseOrderStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new InvalidStateTransitionException("Purchase order", status, target);
        }
        status = target;
    }

    private void requireStatus(PurchaseOrderStatus required, String action) {
        if (status != required) {
            throw new BusinessRuleException("order-not-editable",
                    "Cannot " + action + " a purchase order in status " + status + ".");
        }
    }

    // ---- Accessors ---------------------------------------------------------------------------

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getSupplierTenantId() {
        return supplierTenantId;
    }

    public String getSourceSystem() {
        return sourceSystem;
    }

    public String getExternalReference() {
        return externalReference;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public LocalDate getOrderDate() {
        return orderDate;
    }

    public String getCurrencyCode() {
        return currencyCode;
    }

    public BigDecimal getSubtotal() {
        return subtotal;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }

    public BigDecimal getTotalAmount() {
        return totalAmount;
    }

    public PurchaseOrderStatus getStatus() {
        return status;
    }

    public String getSupplierReference() {
        return supplierReference;
    }

    public LocalDate getEstimatedDeliveryDate() {
        return estimatedDeliveryDate;
    }

    public String getSupplierComments() {
        return supplierComments;
    }

    public String getStatusReason() {
        return statusReason;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<PurchaseOrderItem> getItems() {
        return Collections.unmodifiableList(items);
    }
}
