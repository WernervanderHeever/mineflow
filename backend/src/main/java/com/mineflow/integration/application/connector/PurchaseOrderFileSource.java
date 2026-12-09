package com.mineflow.integration.application.connector;

/**
 * A connector that reads purchase orders from an uploaded file (controlled file-based exchange for
 * systems without usable APIs).
 */
public interface PurchaseOrderFileSource extends ExternalSystemConnector {

    PurchaseOrderBatch parsePurchaseOrders(ConnectorContext context, byte[] content);
}
