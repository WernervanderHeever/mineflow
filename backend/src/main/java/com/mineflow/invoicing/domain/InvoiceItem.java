package com.mineflow.invoicing.domain;

import java.math.BigDecimal;
import java.util.UUID;

import com.mineflow.common.util.Money;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "invoice_items")
public class InvoiceItem {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "invoice_id", nullable = false, updatable = false)
    private Invoice invoice;

    @Column(name = "line_number", nullable = false, updatable = false)
    private int lineNumber;

    @Column(name = "purchase_order_item_id", updatable = false)
    private UUID purchaseOrderItemId;

    @Column(name = "item_code", nullable = false, updatable = false)
    private String itemCode;

    @Column(updatable = false)
    private String description;

    @Column(nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    @Column(name = "unit_price", nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal unitPrice;

    @Column(name = "tax_rate", nullable = false, updatable = false, precision = 9, scale = 4)
    private BigDecimal taxRate;

    @Column(name = "line_total", nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal lineTotal;

    @Column(name = "tax_amount", nullable = false, updatable = false, precision = 19, scale = 4)
    private BigDecimal taxAmount;

    protected InvoiceItem() {
    }

    InvoiceItem(Invoice invoice, int lineNumber, UUID purchaseOrderItemId, String itemCode, String description,
                BigDecimal quantity, BigDecimal unitPrice, BigDecimal taxRate) {
        this.id = UUID.randomUUID();
        this.invoice = invoice;
        this.lineNumber = lineNumber;
        this.purchaseOrderItemId = purchaseOrderItemId;
        this.itemCode = itemCode;
        this.description = description;
        this.quantity = Money.scale(quantity);
        this.unitPrice = Money.scale(unitPrice);
        this.taxRate = Money.scale(taxRate);
        this.lineTotal = Money.lineTotal(this.quantity, this.unitPrice);
        this.taxAmount = Money.percentageOf(this.lineTotal, this.taxRate);
    }

    public UUID getId() {
        return id;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public UUID getPurchaseOrderItemId() {
        return purchaseOrderItemId;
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
}
