package com.mineflow.integration.application.connector;

/**
 * A connector that can pull purchase orders from a remote system (scheduled or manual sync).
 */
public interface PurchaseOrderSource extends ExternalSystemConnector {

    PurchaseOrderBatch fetchPurchaseOrders(ConnectorContext context);
}
