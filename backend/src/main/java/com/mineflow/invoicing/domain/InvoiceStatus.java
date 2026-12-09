package com.mineflow.invoicing.domain;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Invoice lifecycle. MineFlow never initiates payment: APPROVED invoices are EXPORTED to the
 * customer's financial system, which remains the system of record for payment.
 */
public enum InvoiceStatus {
    RECEIVED,
    VALIDATING,
    MATCHED,
    DISCREPANCY,
    APPROVED,
    REJECTED,
    EXPORTED;

    private static final Map<InvoiceStatus, Set<InvoiceStatus>> ALLOWED = new EnumMap<>(InvoiceStatus.class);

    static {
        ALLOWED.put(RECEIVED, EnumSet.of(VALIDATING, REJECTED));
        ALLOWED.put(VALIDATING, EnumSet.of(MATCHED, DISCREPANCY));
        ALLOWED.put(MATCHED, EnumSet.of(APPROVED, REJECTED, VALIDATING));
        ALLOWED.put(DISCREPANCY, EnumSet.of(APPROVED, REJECTED, VALIDATING));
        ALLOWED.put(APPROVED, EnumSet.of(EXPORTED));
        ALLOWED.put(REJECTED, EnumSet.noneOf(InvoiceStatus.class));
        ALLOWED.put(EXPORTED, EnumSet.noneOf(InvoiceStatus.class));
    }

    public boolean canTransitionTo(InvoiceStatus target) {
        return ALLOWED.get(this).contains(target);
    }

    /** Whether a (re-)run of three-way matching is allowed. */
    public boolean isReconcilable() {
        return this == RECEIVED || this == MATCHED || this == DISCREPANCY;
    }

    /** Whether the invoice still counts towards quantities billed against the order. */
    public boolean countsAsBilled() {
        return this != REJECTED;
    }
}
