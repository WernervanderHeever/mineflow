package com.mineflow.integration.application.connector;

import java.util.List;

/**
 * Result of reading purchase orders from an external system: the orders that could be mapped and
 * the records that could not (with reasons).
 */
public record PurchaseOrderBatch(List<CanonicalPurchaseOrder> orders, List<String> errors) {
}
