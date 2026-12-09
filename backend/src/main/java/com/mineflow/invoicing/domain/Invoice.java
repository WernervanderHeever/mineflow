package com.mineflow.invoicing.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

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
 * Supplier invoice. Header amounts are the amounts stated by the supplier; line totals are computed by
 * MineFlow. Reconciliation compares the two as well as the order and goods received.
 */
@Entity
@Table(name = "invoices")
public class Invoice {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "supplier_tenant_id", nullable = false, updatable = false)
    private UUID supplierTenantId;

    @Column(name = "purchase_order_id", nullable = false, updatable = false)
    private UUID purchaseOrderId;

    @Column(name = "invoice_number", nullable = false, updatable = false)
    private String invoiceNumber;

    @Column(name = "invoice_date", nullable = false, updatable = false)
    private LocalDate invoiceDate;

    @Column(name = "currency_code", nullable = false, updatable = false)
    private String currencyCode;

    @Column(nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal subtotal;

    @Column(name = "tax_amount", nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount;

    @Column(name = "total_amount", nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private InvoiceStatus status;

    @Column(name = "exported_at")
    private Instant exportedAt;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @OneToMany(mappedBy = "invoice", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("lineNumber ASC")
    private List<InvoiceItem> items = new ArrayList<>();

    protected Invoice() {
    }

    public Invoice(UUID tenantId, UUID supplierTenantId, UUID purchaseOrderId, String invoiceNumber,
                   LocalDate invoiceDate, String currencyCode, BigDecimal subtotal, BigDecimal taxAmount,
                   BigDecimal totalAmount) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.supplierTenantId = supplierTenantId;
        this.purchaseOrderId = purchaseOrderId;
        this.invoiceNumber = invoiceNumber;
        this.invoiceDate = invoiceDate;
        this.currencyCode = currencyCode;
        this.subtotal = Money.scale(subtotal);
        this.taxAmount = Money.scale(taxAmount);
        this.totalAmount = Money.scale(totalAmount);
        this.status = InvoiceStatus.RECEIVED;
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

    public void addItem(int lineNumber, UUID purchaseOrderItemId, String itemCode, String description,
                        BigDecimal quantity, BigDecimal unitPrice, BigDecimal taxRate) {
        items.add(new InvoiceItem(this, lineNumber, purchaseOrderItemId, itemCode, description, quantity, unitPrice,
                taxRate));
    }

    public void transitionTo(InvoiceStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new InvalidStateTransitionException("Invoice", status, target);
        }
        status = target;
        if (target == InvoiceStatus.EXPORTED) {
            exportedAt = Instant.now();
        }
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

    public UUID getSupplierTenantId() {
        return supplierTenantId;
    }

    public UUID getPurchaseOrderId() {
        return purchaseOrderId;
    }

    public String getInvoiceNumber() {
        return invoiceNumber;
    }

    public LocalDate getInvoiceDate() {
        return invoiceDate;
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

    public InvoiceStatus getStatus() {
        return status;
    }

    public Instant getExportedAt() {
        return exportedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public List<InvoiceItem> getItems() {
        return Collections.unmodifiableList(items);
    }
}
