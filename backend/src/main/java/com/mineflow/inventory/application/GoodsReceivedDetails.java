package com.mineflow.inventory.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.mineflow.inventory.domain.GoodsReceived;

public record GoodsReceivedDetails(UUID id, UUID tenantId, UUID purchaseOrderId, UUID deliveryId,
                                   UUID supplierTenantId, String receiptReference, UUID receivedBy,
                                   Instant receivedAt, String status, String notes, List<Item> items) {

    public record Item(UUID id, UUID purchaseOrderItemId, BigDecimal quantityExpected, BigDecimal quantityReceived,
                       BigDecimal quantityRejected, String rejectionReason) {
    }

    public static GoodsReceivedDetails from(GoodsReceived grn) {
        return new GoodsReceivedDetails(grn.getId(), grn.getTenantId(), grn.getPurchaseOrderId(), grn.getDeliveryId(),
                grn.getSupplierTenantId(), grn.getReceiptReference(), grn.getReceivedBy(), grn.getReceivedAt(),
                grn.getStatus(), grn.getNotes(), grn.getItems().stream()
                .map(item -> new Item(item.getId(), item.getPurchaseOrderItemId(), item.getQuantityExpected(),
                        item.getQuantityReceived(), item.getQuantityRejected(), item.getRejectionReason()))
                .toList());
    }
}
