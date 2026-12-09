package com.mineflow.reconciliation.domain;

public enum ReconciliationStatus {
    MATCHED,
    EXCEPTIONS,
    RESOLVED_APPROVED,
    RESOLVED_REJECTED,
    SUPERSEDED;

    public boolean isOpen() {
        return this == MATCHED || this == EXCEPTIONS;
    }
}
