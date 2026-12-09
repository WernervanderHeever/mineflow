package com.mineflow.notification.application;

import java.util.Map;
import java.util.Set;

import com.mineflow.common.events.EventTypes;

/**
 * Maps domain events to human-readable notification text. Events not listed produce no notification.
 */
final class NotificationMessages {

    /** Events important enough to also send by email. */
    static final Set<String> EMAIL_EVENTS = Set.of(
            EventTypes.PURCHASE_ORDER_SUBMITTED,
            EventTypes.PURCHASE_ORDER_CONFIRMED,
            EventTypes.PURCHASE_ORDER_REJECTED,
            EventTypes.RECONCILIATION_EXCEPTION_RAISED,
            EventTypes.INTEGRATION_FAILED,
            EventTypes.SUPPLIER_RELATIONSHIP_CREATED);

    record Message(String title, String body) {
    }

    private NotificationMessages() {
    }

    static Message forEvent(String eventType, Map<String, Object> payload) {
        String order = text(payload, "orderNumber");
        String invoice = text(payload, "invoiceNumber");
        String delivery = text(payload, "deliveryReference");
        return switch (eventType) {
            case EventTypes.SUPPLIER_RELATIONSHIP_CREATED -> new Message("New customer relationship request",
                    text(payload, "customerName") + " has invited your organisation to trade on MineFlow.");
            case EventTypes.SUPPLIER_RELATIONSHIP_ACTIVATED -> new Message("Supplier relationship active",
                    "A supplier accepted your relationship request.");
            case EventTypes.PURCHASE_ORDER_SUBMITTED -> new Message("New purchase order " + order,
                    "Purchase order " + order + " is awaiting your confirmation.");
            case EventTypes.PURCHASE_ORDER_CONFIRMED -> new Message("Purchase order " + order + " confirmed",
                    "The supplier accepted purchase order " + order + ".");
            case EventTypes.PURCHASE_ORDER_REJECTED -> new Message("Purchase order " + order + " rejected",
                    "The supplier rejected purchase order " + order + ".");
            case EventTypes.PURCHASE_ORDER_CANCELLED -> new Message("Purchase order " + order + " cancelled",
                    "Purchase order " + order + " was cancelled by the customer.");
            case EventTypes.DELIVERY_CREATED -> new Message("Delivery " + delivery + " scheduled",
                    "A delivery has been scheduled for purchase order " + order + ".");
            case EventTypes.DELIVERY_DISPATCHED -> new Message("Delivery " + delivery + " dispatched",
                    "Delivery " + delivery + " is on its way.");
            case EventTypes.DELIVERY_COMPLETED -> new Message("Delivery " + delivery + " delivered",
                    "Delivery " + delivery + " has been recorded as delivered.");
            case EventTypes.GOODS_RECEIVED_RECORDED -> new Message("Goods received for " + order,
                    "The customer recorded goods received (" + text(payload, "receiptReference") + ") for order "
                            + order + ".");
            case EventTypes.INVOICE_RECEIVED -> new Message("Invoice " + invoice + " received",
                    "Invoice " + invoice + " for order " + order + " was received and is being matched.");
            case EventTypes.INVOICE_VALIDATED -> new Message("Invoice " + invoice + ": " + text(payload, "status"),
                    "Invoice " + invoice + " is now " + text(payload, "status") + ".");
            case EventTypes.RECONCILIATION_EXCEPTION_RAISED -> new Message("Invoice " + invoice + " has discrepancies",
                    "Three-way matching found: " + text(payload, "discrepancyTypes") + ".");
            case EventTypes.RECONCILIATION_COMPLETED -> new Message("Reconciliation " + text(payload, "status"),
                    "Reconciliation for invoice " + (invoice.isEmpty() ? text(payload, "invoiceId") : invoice)
                            + " is " + text(payload, "status") + ".");
            case EventTypes.INTEGRATION_FAILED -> new Message("Integration failure: " + text(payload, "integrationName"),
                    "Integration run failed: " + text(payload, "message"));
            default -> null;
        };
    }

    private static String text(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        return value == null ? "" : value.toString();
    }
}
