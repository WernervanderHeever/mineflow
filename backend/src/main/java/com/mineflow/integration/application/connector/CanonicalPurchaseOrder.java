package com.mineflow.integration.application.connector;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * MineFlow's canonical purchase order as produced by connectors. The supplier is identified by the
 * customer's own vendor code (supplier_code on the supplier relationship).
 */
public record CanonicalPurchaseOrder(
        String externalReference,
        String orderNumber,
        LocalDate orderDate,
        String supplierCode,
        String currencyCode,
        List<Line> lines) {

    public record Line(int lineNumber, String itemCode, String description, BigDecimal quantity,
                       String unitOfMeasure, BigDecimal unitPrice, BigDecimal taxRate) {
    }
}
