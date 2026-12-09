package com.mineflow.common.events;

/**
 * Domain event names. Also used as RabbitMQ routing keys. Event schemas are versioned through
 * the envelope's eventVersion field; additive changes keep the version, breaking changes bump it.
 */
public final class EventTypes {

    public static final String TENANT_CREATED = "TenantCreated";
    public static final String TENANT_ACTIVATED = "TenantActivated";
    public static final String SUPPLIER_RELATIONSHIP_CREATED = "SupplierRelationshipCreated";
    public static final String SUPPLIER_RELATIONSHIP_ACTIVATED = "SupplierRelationshipActivated";

    public static final String PURCHASE_ORDER_CREATED = "PurchaseOrderCreated";
    public static final String PURCHASE_ORDER_SUBMITTED = "PurchaseOrderSubmitted";
    public static final String PURCHASE_ORDER_CONFIRMED = "PurchaseOrderConfirmed";
    public static final String PURCHASE_ORDER_REJECTED = "PurchaseOrderRejected";
    public static final String PURCHASE_ORDER_CANCELLED = "PurchaseOrderCancelled";
    public static final String PURCHASE_ORDER_CLOSED = "PurchaseOrderClosed";

    public static final String DELIVERY_CREATED = "DeliveryCreated";
    public static final String DELIVERY_DISPATCHED = "DeliveryDispatched";
    public static final String DELIVERY_COMPLETED = "DeliveryCompleted";
    public static final String DELIVERY_CANCELLED = "DeliveryCancelled";

    public static final String GOODS_RECEIVED_RECORDED = "GoodsReceivedRecorded";
    public static final String INVOICE_RECEIVED = "InvoiceReceived";
    public static final String INVOICE_VALIDATED = "InvoiceValidated";
    public static final String INVOICE_EXPORTED = "InvoiceExported";

    public static final String RECONCILIATION_COMPLETED = "ReconciliationCompleted";
    public static final String RECONCILIATION_EXCEPTION_RAISED = "ReconciliationExceptionRaised";

    public static final String INTEGRATION_FAILED = "IntegrationFailed";
    public static final String NOTIFICATION_REQUESTED = "NotificationRequested";

    /** Payload key listing the tenants that should be notified about an event. */
    public static final String RECIPIENTS = "recipientTenantIds";

    private EventTypes() {
    }
}
