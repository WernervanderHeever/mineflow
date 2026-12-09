package com.mineflow.delivery.application;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import com.mineflow.delivery.domain.DeliveryStatus;

/**
 * Public interface of the delivery module for the goods-received (inventory) module.
 */
public interface DeliveryFacade {

    /** Returns a delivery owned by the receiving organisation, with shipped quantity per order line. */
    DeliveryView getForReceipt(UUID deliveryId, UUID customerTenantId);

    /** Marks the delivery as delivered if goods were received before the supplier confirmed arrival. */
    void markArrived(UUID deliveryId, UUID customerTenantId);

    record DeliveryView(UUID id, UUID purchaseOrderId, DeliveryStatus status, Map<UUID, BigDecimal> quantities) {
    }
}
