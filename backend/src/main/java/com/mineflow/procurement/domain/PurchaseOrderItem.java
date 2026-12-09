package com.mineflow.procurement.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.mineflow.common.exception.BusinessRuleException;
import com.mineflow.common.util.Money;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "purchase_order_items")
public class PurchaseOrderItem {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "purchase_order_id", nullable = false, updatable = false)
    private PurchaseOrder purchaseOrder;

    @Column(name = "line_number", nullable = false)
    private int lineNumber;

    @Column(name = "item_code", nullable = false)
    private String itemCode;

    @Column(nullable = false)
    private String description;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Column(name = "unit_of_measure", nullable = false)
    private String unitOfMeasure;

    @Column(name = "unit_price", nullable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice;

    @Column(name = "tax_rate", nullable = false, precision = 9, scale = 4)
    private BigDecimal taxRate;

    @Column(name = "line_total", nullable = false, precision = 19, scale = 4)
    private BigDecimal lineTotal;

    @Column(name = "tax_amount", nullable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount;

    @Column(name = "quantity_received", nullable = false, precision = 19, scale = 4)
    private BigDecimal quantityReceived;

    @Column(name = "quantity_rejected", nullable = false, precision = 19, scale = 4)
    private BigDecimal quantityRejected;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected PurchaseOrderItem() {
    }

    PurchaseOrderItem(PurchaseOrder purchaseOrder, int lineNumber, String itemCode, String description,
                      BigDecimal quantity, String unitOfMeasure, BigDecimal unitPrice, BigDecimal taxRate) {
        this.id = UUID.randomUUID();
        this.purchaseOrder = purchaseOrder;
        this.lineNumber = lineNumber;
        this.itemCode = itemCode;
        this.description = description;
        this.quantity = Money.scale(quantity);
        this.unitOfMeasure = unitOfMeasure;
        this.unitPrice = Money.scale(unitPrice);
        this.taxRate = Money.scale(taxRate);
        this.lineTotal = Money.lineTotal(this.quantity, this.unitPrice);
        this.taxAmount = Money.percentageOf(this.lineTotal, this.taxRate);
        this.quantityReceived = Money.zero();
        this.quantityRejected = Money.zero();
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

    /** Quantity still to be received in acceptable condition. */
    public BigDecimal outstandingQuantity() {
        return quantity.subtract(quantityReceived).max(BigDecimal.ZERO);
    }

    public boolean isFullyReceived() {
        return quantityReceived.compareTo(quantity) >= 0;
    }

    void recordReceipt(BigDecimal accepted, BigDecimal rejected) {
        if (accepted.signum() < 0 || rejected.signum() < 0) {
            throw new BusinessRuleException("invalid-quantity", "Receipt quantities cannot be negative.");
        }
        if (accepted.compareTo(outstandingQuantity()) > 0) {
            throw new BusinessRuleException("over-receipt", "Line " + lineNumber + ": received quantity " + accepted
                    + " exceeds the outstanding quantity " + outstandingQuantity() + ".");
        }
        quantityReceived = Money.scale(quantityReceived.add(accepted));
        quantityRejected = Money.scale(quantityRejected.add(rejected));
    }

    public UUID getId() {
        return id;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public String getItemCode() {
        return itemCode;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public String getUnitOfMeasure() {
        return unitOfMeasure;
    }

    public BigDecimal getUnitPrice() {
        return unitPrice;
    }

    public BigDecimal getTaxRate() {
        return taxRate;
    }

    public BigDecimal getLineTotal() {
        return lineTotal;
    }

    public BigDecimal getTaxAmount() {
        return taxAmount;
    }

    public BigDecimal getQuantityReceived() {
        return quantityReceived;
    }

    public BigDecimal getQuantityRejected() {
        return quantityRejected;
    }
}
