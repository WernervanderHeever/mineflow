package com.mineflow.delivery.domain;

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
@Table(name = "delivery_items")
public class DeliveryItem {

    @Id
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "delivery_id", nullable = false, updatable = false)
    private Delivery delivery;

    @Column(name = "purchase_order_item_id", nullable = false, updatable = false)
    private UUID purchaseOrderItemId;

    @Column(nullable = false, precision = 19, scale = 4)
    private BigDecimal quantity;

    protected DeliveryItem() {
    }

    DeliveryItem(Delivery delivery, UUID purchaseOrderItemId, BigDecimal quantity) {
        this.id = UUID.randomUUID();
        this.delivery = delivery;
        this.purchaseOrderItemId = purchaseOrderItemId;
        this.quantity = Money.scale(quantity);
    }

    public UUID getId() {
        return id;
    }

    public UUID getPurchaseOrderItemId() {
        return purchaseOrderItemId;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }
}
