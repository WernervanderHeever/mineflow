package com.mineflow.invoicing.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.mineflow.invoicing.domain.Invoice;
import com.mineflow.invoicing.domain.InvoiceItem;
import com.mineflow.invoicing.domain.InvoiceStatus;

public record InvoiceDetails(UUID id, UUID tenantId, UUID supplierTenantId, UUID purchaseOrderId, String invoiceNumber,
                             LocalDate invoiceDate, String currencyCode, BigDecimal subtotal, BigDecimal taxAmount,
                             BigDecimal totalAmount, InvoiceStatus status, Instant exportedAt, Instant createdAt,
                             Instant updatedAt, List<Item> items) {

    public record Item(UUID id, int lineNumber, UUID purchaseOrderItemId, String itemCode, String description,
                       BigDecimal quantity, BigDecimal unitPrice, BigDecimal taxRate, BigDecimal lineTotal,
                       BigDecimal taxAmount) {

        static Item from(InvoiceItem item) {
            return new Item(item.getId(), item.getLineNumber(), item.getPurchaseOrderItemId(), item.getItemCode(),
                    item.getDescription(), item.getQuantity(), item.getUnitPrice(), item.getTaxRate(),
                    item.getLineTotal(), item.getTaxAmount());
        }
    }

    public static InvoiceDetails from(Invoice invoice) {
        return new InvoiceDetails(invoice.getId(), invoice.getTenantId(), invoice.getSupplierTenantId(),
                invoice.getPurchaseOrderId(), invoice.getInvoiceNumber(), invoice.getInvoiceDate(),
                invoice.getCurrencyCode(), invoice.getSubtotal(), invoice.getTaxAmount(), invoice.getTotalAmount(),
                invoice.getStatus(), invoice.getExportedAt(), invoice.getCreatedAt(), invoice.getUpdatedAt(),
                invoice.getItems().stream().map(Item::from).toList());
    }
}
