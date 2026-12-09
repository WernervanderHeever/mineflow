package com.mineflow.procurement.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Canonical purchase order input, used by the REST API and by integration connectors alike.
 */
public record PurchaseOrderCommand(
        UUID supplierTenantId,
        String externalReference,
        String orderNumber,
        LocalDate orderDate,
        String currencyCode,
        List<Line> lines) {

    public record Line(int lineNumber, String itemCode, String description, BigDecimal quantity,
                       String unitOfMeasure, BigDecimal unitPrice, BigDecimal taxRate) {
    }
}
