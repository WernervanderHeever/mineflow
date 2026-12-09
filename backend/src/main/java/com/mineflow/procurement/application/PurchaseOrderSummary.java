package com.mineflow.procurement.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.mineflow.procurement.domain.PurchaseOrder;
import com.mineflow.procurement.domain.PurchaseOrderStatus;

public record PurchaseOrderSummary(UUID id, UUID tenantId, UUID supplierTenantId, String orderNumber,
                                   String externalReference, LocalDate orderDate, String currencyCode,
                                   BigDecimal totalAmount, PurchaseOrderStatus status, Instant createdAt) {

    public static PurchaseOrderSummary from(PurchaseOrder po) {
        return new PurchaseOrderSummary(po.getId(), po.getTenantId(), po.getSupplierTenantId(), po.getOrderNumber(),
                po.getExternalReference(), po.getOrderDate(), po.getCurrencyCode(), po.getTotalAmount(),
                po.getStatus(), po.getCreatedAt());
    }
}
