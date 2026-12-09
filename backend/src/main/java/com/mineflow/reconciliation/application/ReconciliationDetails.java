package com.mineflow.reconciliation.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.mineflow.reconciliation.domain.DiscrepancyStatus;
import com.mineflow.reconciliation.domain.DiscrepancyType;
import com.mineflow.reconciliation.domain.Reconciliation;
import com.mineflow.reconciliation.domain.ReconciliationDiscrepancy;
import com.mineflow.reconciliation.domain.ReconciliationStatus;

public record ReconciliationDetails(UUID id, UUID tenantId, UUID invoiceId, UUID purchaseOrderId,
                                    UUID supplierTenantId, ReconciliationStatus status, UUID performedBy,
                                    Instant performedAt, UUID resolvedBy, Instant resolvedAt,
                                    String resolutionComment, List<Discrepancy> discrepancies) {

    public record Discrepancy(UUID id, UUID reconciliationId, DiscrepancyType type, String lineReference,
                              String expectedValue, String actualValue, String message, DiscrepancyStatus status,
                              Instant createdAt) {

        public static Discrepancy from(ReconciliationDiscrepancy discrepancy) {
            return new Discrepancy(discrepancy.getId(), discrepancy.getReconciliation().getId(), discrepancy.getType(),
                    discrepancy.getLineReference(), discrepancy.getExpectedValue(), discrepancy.getActualValue(),
                    discrepancy.getMessage(), discrepancy.getStatus(), discrepancy.getCreatedAt());
        }
    }

    public static ReconciliationDetails from(Reconciliation reconciliation) {
        return new ReconciliationDetails(reconciliation.getId(), reconciliation.getTenantId(),
                reconciliation.getInvoiceId(), reconciliation.getPurchaseOrderId(),
                reconciliation.getSupplierTenantId(), reconciliation.getStatus(), reconciliation.getPerformedBy(),
                reconciliation.getPerformedAt(), reconciliation.getResolvedBy(), reconciliation.getResolvedAt(),
                reconciliation.getResolutionComment(),
                reconciliation.getDiscrepancies().stream().map(Discrepancy::from).toList());
    }
}
