package com.mineflow.procurement.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.mineflow.procurement.domain.PurchaseOrder;
import com.mineflow.procurement.domain.PurchaseOrderItem;
import com.mineflow.procurement.domain.PurchaseOrderStatus;

/**
 * Read model returned by the procurement API (mapped inside the transaction).
 */
public record PurchaseOrderDetails(
        UUID id,
        UUID tenantId,
        UUID supplierTenantId,
        String sourceSystem,
        String externalReference,
        String orderNumber,
        LocalDate orderDate,
        String currencyCode,
        BigDecimal subtotal,
        BigDecimal taxAmount,
        BigDecimal totalAmount,
        PurchaseOrderStatus status,
        String supplierReference,
        LocalDate estimatedDeliveryDate,
        String supplierComments,
        String statusReason,
        Long version,
        Instant createdAt,
        Instant updatedAt,
        List<Item> items) {

    public record Item(UUID id, int lineNumber, String itemCode, String description, BigDecimal quantity,
                       String unitOfMeasure, BigDecimal unitPrice, BigDecimal taxRate, BigDecimal lineTotal,
                       BigDecimal taxAmount, BigDecimal quantityReceived, BigDecimal quantityRejected,
                       BigDecimal quantityOutstanding) {

        static Item from(PurchaseOrderItem item) {
            return new Item(item.getId(), item.getLineNumber(), item.getItemCode(), item.getDescription(),
                    item.getQuantity(), item.getUnitOfMeasure(), item.getUnitPrice(), item.getTaxRate(),
                    item.getLineTotal(), item.getTaxAmount(), item.getQuantityReceived(), item.getQuantityRejected(),
                    item.outstandingQuantity());
        }
    }

    public static PurchaseOrderDetails from(PurchaseOrder po) {
        return new PurchaseOrderDetails(po.getId(), po.getTenantId(), po.getSupplierTenantId(), po.getSourceSystem(),
                po.getExternalReference(), po.getOrderNumber(), po.getOrderDate(), po.getCurrencyCode(),
                po.getSubtotal(), po.getTaxAmount(), po.getTotalAmount(), po.getStatus(), po.getSupplierReference(),
                po.getEstimatedDeliveryDate(), po.getSupplierComments(), po.getStatusReason(), po.getVersion(),
                po.getCreatedAt(), po.getUpdatedAt(), po.getItems().stream().map(Item::from).toList());
    }
}
