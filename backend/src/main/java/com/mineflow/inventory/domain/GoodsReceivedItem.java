package com.mineflow.inventory.domain;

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

import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "goods_received_items")
public class GoodsReceivedItem {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "goods_received_id", nullable = false, updatable = false)
    private GoodsReceived goodsReceived;

    @Column(name = "purchase_order_item_id", nullable = false, updatable = false)
    private UUID purchaseOrderItemId;

    @Column(name = "quantity_expected", nullable = false, precision = 19, scale = 4)
    private BigDecimal quantityExpected;

    @Column(name = "quantity_received", nullable = false, precision = 19, scale = 4)
    private BigDecimal quantityReceived;

    @Column(name = "quantity_rejected", nullable = false, precision = 19, scale = 4)
    private BigDecimal quantityRejected;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    protected GoodsReceivedItem() {
    }

    GoodsReceivedItem(GoodsReceived goodsReceived, UUID purchaseOrderItemId, BigDecimal quantityExpected,
                      BigDecimal quantityReceived, BigDecimal quantityRejected, String rejectionReason) {
        this.id = UUID.randomUUID();
        this.goodsReceived = goodsReceived;
        this.purchaseOrderItemId = purchaseOrderItemId;
        this.quantityExpected = Money.scale(quantityExpected);
        this.quantityReceived = Money.scale(quantityReceived);
        this.quantityRejected = Money.scale(quantityRejected);
        this.rejectionReason = rejectionReason;
    }

    public UUID getId() {
        return id;
    }

    public UUID getPurchaseOrderItemId() {
        return purchaseOrderItemId;
    }

    public BigDecimal getQuantityExpected() {
        return quantityExpected;
    }

    public BigDecimal getQuantityReceived() {
        return quantityReceived;
    }

    public BigDecimal getQuantityRejected() {
        return quantityRejected;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }
}
