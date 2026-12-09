package com.mineflow.invoicing.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mineflow.invoicing.domain.InvoiceStatus;

/**
 * Public interface of the invoicing module for reconciliation and integration exports.
 */
public interface InvoiceFacade {

    InvoiceView getForCustomer(UUID invoiceId, UUID customerTenantId);

    /** System-level lookup for background processing (no user context). */
    InvoiceView getById(UUID invoiceId);

    void changeStatus(UUID invoiceId, InvoiceStatus target);

    Map<UUID, BigDecimal> quantitiesInvoicedElsewhere(UUID purchaseOrderId, UUID excludeInvoiceId);

    boolean hasPossibleDuplicate(UUID invoiceId);

    List<InvoiceView> findApprovedForExport(UUID customerTenantId);

    record InvoiceView(UUID id, UUID tenantId, UUID supplierTenantId, UUID purchaseOrderId, String invoiceNumber,
                       LocalDate invoiceDate, String currencyCode, BigDecimal subtotal, BigDecimal taxAmount,
                       BigDecimal totalAmount, InvoiceStatus status, List<LineView> lines) {
    }

    record LineView(int lineNumber, UUID purchaseOrderItemId, String itemCode, String description,
                    BigDecimal quantity, BigDecimal unitPrice, BigDecimal taxRate, BigDecimal lineTotal,
                    BigDecimal taxAmount) {
    }
}
