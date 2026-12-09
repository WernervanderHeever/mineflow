package com.mineflow.delivery.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.mineflow.delivery.domain.Delivery;
import com.mineflow.delivery.domain.DeliveryStatus;

public record DeliveryDetails(UUID id, UUID tenantId, UUID purchaseOrderId, UUID supplierTenantId,
                              String deliveryReference, Instant expectedDate, Instant dispatchedAt,
                              Instant actualDeliveryDate, DeliveryStatus status, String carrier, String notes,
                              Instant createdAt, Instant updatedAt, List<Item> items) {

    public record Item(UUID id, UUID purchaseOrderItemId, BigDecimal quantity) {
    }

    public static DeliveryDetails from(Delivery delivery) {
        return new DeliveryDetails(delivery.getId(), delivery.getTenantId(), delivery.getPurchaseOrderId(),
                delivery.getSupplierTenantId(), delivery.getDeliveryReference(), delivery.getExpectedDate(),
                delivery.getDispatchedAt(), delivery.getActualDeliveryDate(), delivery.getStatus(),
                delivery.getCarrier(), delivery.getNotes(), delivery.getCreatedAt(), delivery.getUpdatedAt(),
                delivery.getItems().stream()
                        .map(item -> new Item(item.getId(), item.getPurchaseOrderItemId(), item.getQuantity()))
                        .toList());
    }
}
