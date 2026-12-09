package com.mineflow.procurement.domain;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Purchase order lifecycle. Transitions are explicit; anything not listed here is rejected.
 *
 * <pre>
 * DRAFT -> SUBMITTED -> ACKNOWLEDGED -> PARTIALLY_RECEIVED -> FULLY_RECEIVED -> CLOSED
 *            |   \-> PARTIALLY_CONFIRMED -/                \-> CLOSED (short-close)
 *            +-> REJECTED
 * DRAFT / SUBMITTED / PARTIALLY_CONFIRMED / ACKNOWLEDGED -> CANCELLED (only before any receipt)
 * </pre>
 */
public enum PurchaseOrderStatus {
    DRAFT,
    SUBMITTED,
    ACKNOWLEDGED,
    PARTIALLY_CONFIRMED,
    REJECTED,
    PARTIALLY_RECEIVED,
    FULLY_RECEIVED,
    CLOSED,
    CANCELLED;

    private static final Map<PurchaseOrderStatus, Set<PurchaseOrderStatus>> ALLOWED =
            new EnumMap<>(PurchaseOrderStatus.class);

    static {
        ALLOWED.put(DRAFT, EnumSet.of(SUBMITTED, CANCELLED));
        ALLOWED.put(SUBMITTED, EnumSet.of(ACKNOWLEDGED, PARTIALLY_CONFIRMED, REJECTED, CANCELLED));
        ALLOWED.put(PARTIALLY_CONFIRMED, EnumSet.of(ACKNOWLEDGED, PARTIALLY_RECEIVED, FULLY_RECEIVED, CANCELLED));
        ALLOWED.put(ACKNOWLEDGED, EnumSet.of(PARTIALLY_RECEIVED, FULLY_RECEIVED, CANCELLED));
        ALLOWED.put(PARTIALLY_RECEIVED, EnumSet.of(FULLY_RECEIVED, CLOSED));
        ALLOWED.put(FULLY_RECEIVED, EnumSet.of(CLOSED));
        ALLOWED.put(REJECTED, EnumSet.noneOf(PurchaseOrderStatus.class));
        ALLOWED.put(CLOSED, EnumSet.noneOf(PurchaseOrderStatus.class));
        ALLOWED.put(CANCELLED, EnumSet.noneOf(PurchaseOrderStatus.class));
    }

    public boolean canTransitionTo(PurchaseOrderStatus target) {
        return ALLOWED.get(this).contains(target);
    }

    public boolean isTerminal() {
        return ALLOWED.get(this).isEmpty();
    }

    /** Whether deliveries and goods receipts may be recorded against an order in this status. */
    public boolean acceptsDeliveries() {
        return this == ACKNOWLEDGED || this == PARTIALLY_CONFIRMED || this == PARTIALLY_RECEIVED;
    }

    /** Whether the supplier may invoice an order in this status. */
    public boolean acceptsInvoices() {
        return this == ACKNOWLEDGED || this == PARTIALLY_CONFIRMED || this == PARTIALLY_RECEIVED
                || this == FULLY_RECEIVED || this == CLOSED;
    }
}
