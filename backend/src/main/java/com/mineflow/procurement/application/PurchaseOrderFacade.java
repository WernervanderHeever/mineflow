package com.mineflow.procurement.application;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mineflow.procurement.domain.PurchaseOrderStatus;

/**
 * Public interface of the procurement module for the delivery, inventory, invoicing, reconciliation
 * and integration modules. Callers pass the tenant explicitly; visibility rules are enforced here.
 */
public interface PurchaseOrderFacade {

    /** Returns the order if it is visible to the organisation (customer, or supplier once submitted). */
    PurchaseOrderView getVisible(UUID purchaseOrderId, UUID organisationId);

    /** Applies a goods receipt on behalf of the customer organisation and updates the order status. */
    PurchaseOrderView applyGoodsReceipt(UUID purchaseOrderId, UUID customerTenantId, List<ReceiptLine> lines);

    /** Creates an order from an integration (idempotent per source system and external reference). */
    ImportResult importOrder(UUID customerTenantId, String sourceSystem, PurchaseOrderCommand command,
                             boolean submit);

    record ReceiptLine(UUID purchaseOrderItemId, BigDecimal quantityAccepted, BigDecimal quantityRejected) {
    }

    record ImportResult(UUID purchaseOrderId, boolean created) {
    }

    record PurchaseOrderView(UUID id, UUID tenantId, UUID supplierTenantId, String orderNumber, String currencyCode,
                             PurchaseOrderStatus status, BigDecimal subtotal, BigDecimal taxAmount,
                             BigDecimal totalAmount, List<LineView> items) {

        public Optional<LineView> item(UUID itemId) {
            return items.stream().filter(line -> line.id().equals(itemId)).findFirst();
        }
    }

    record LineView(UUID id, int lineNumber, String itemCode, String description, BigDecimal quantity,
                    BigDecimal unitPrice, BigDecimal taxRate, BigDecimal quantityReceived,
                    BigDecimal quantityRejected) {

        public BigDecimal outstanding() {
            return quantity.subtract(quantityReceived).max(BigDecimal.ZERO);
        }
    }
}
