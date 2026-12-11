package com.mineflow.invoicing.application;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mineflow.audit.application.AuditService;
import com.mineflow.common.events.DomainEventPublisher;
import com.mineflow.common.events.EventTypes;
import com.mineflow.common.exception.BadRequestException;
import com.mineflow.common.exception.BusinessRuleException;
import com.mineflow.common.exception.ConflictException;
import com.mineflow.common.exception.ForbiddenOperationException;
import com.mineflow.common.exception.NotFoundException;
import com.mineflow.common.response.PageRequests;
import com.mineflow.common.response.PageResponse;
import com.mineflow.common.security.CurrentUser;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.util.Payloads;
import com.mineflow.invoicing.domain.Invoice;
import com.mineflow.invoicing.domain.InvoiceItem;
import com.mineflow.invoicing.domain.InvoiceStatus;
import com.mineflow.invoicing.infrastructure.InvoiceRepository;
import com.mineflow.procurement.application.PurchaseOrderFacade;
import com.mineflow.procurement.application.PurchaseOrderFacade.PurchaseOrderView;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class InvoiceService implements InvoiceFacade {

    private static final String ENTITY = "Invoice";

    private final InvoiceRepository invoices;
    private final PurchaseOrderFacade purchaseOrders;
    private final AuditService audit;
    private final DomainEventPublisher events;
    private final ApplicationEventPublisher applicationEvents;

    public InvoiceService(InvoiceRepository invoices, PurchaseOrderFacade purchaseOrders, AuditService audit,
                          DomainEventPublisher events, ApplicationEventPublisher applicationEvents) {
        this.invoices = invoices;
        this.purchaseOrders = purchaseOrders;
        this.audit = audit;
        this.events = events;
        this.applicationEvents = applicationEvents;
    }

    public record InvoiceLineCommand(int lineNumber, UUID purchaseOrderItemId, String itemCode, String description,
                                     BigDecimal quantity, BigDecimal unitPrice, BigDecimal taxRate) {
    }

    public record SubmitInvoiceCommand(UUID purchaseOrderId, String invoiceNumber, LocalDate invoiceDate,
                                       String currencyCode, BigDecimal subtotal, BigDecimal taxAmount,
                                       BigDecimal totalAmount, List<InvoiceLineCommand> lines) {
    }

    @Transactional
    public InvoiceDetails submit(SubmitInvoiceCommand command) {
        CurrentUser user = SecurityUtils.currentUser();
        PurchaseOrderView po = purchaseOrders.getVisible(command.purchaseOrderId(), user.tenantId());
        if (!po.supplierTenantId().equals(user.tenantId())) {
            throw new ForbiddenOperationException("Only the supplier on the order can submit invoices against it.");
        }
        if (!po.status().acceptsInvoices()) {
            throw new BusinessRuleException("order-not-invoiceable",
                    "Invoices cannot be submitted for an order in status " + po.status() + ".");
        }
        if (invoices.existsByTenantIdAndSupplierTenantIdAndInvoiceNumber(po.tenantId(), user.tenantId(),
                command.invoiceNumber())) {
            throw new ConflictException("duplicate-invoice",
                    "Invoice " + command.invoiceNumber() + " has already been submitted to this customer.");
        }
        if (command.lines() == null || command.lines().isEmpty()) {
            throw new BadRequestException("lines-required", "An invoice needs at least one line.");
        }

        Invoice invoice = new Invoice(po.tenantId(), user.tenantId(), po.id(), command.invoiceNumber(),
                command.invoiceDate(), command.currencyCode(), command.subtotal(), command.taxAmount(),
                command.totalAmount());
        Set<Integer> lineNumbers = new HashSet<>();
        for (InvoiceLineCommand line : command.lines()) {
            if (!lineNumbers.add(line.lineNumber())) {
                throw new BadRequestException("duplicate-line-number",
                        "Line number " + line.lineNumber() + " appears more than once.");
            }
            UUID orderLineId = resolveOrderLine(po, line);
            invoice.addItem(line.lineNumber(), orderLineId, line.itemCode().trim(), line.description(),
                    line.quantity(), line.unitPrice(), line.taxRate());
        }
        invoice = invoices.save(invoice);

        audit.record(invoice.getTenantId(), ENTITY, invoice.getId(), "RECEIVED", null, Payloads.of(
                "invoiceNumber", invoice.getInvoiceNumber(), "purchaseOrderId", po.id(),
                "totalAmount", invoice.getTotalAmount(), "currencyCode", invoice.getCurrencyCode()));
        events.publish(EventTypes.INVOICE_RECEIVED, invoice.getTenantId(), ENTITY, invoice.getId(), Payloads.of(
                "invoiceNumber", invoice.getInvoiceNumber(),
                "purchaseOrderId", po.id().toString(),
                "orderNumber", po.orderNumber(),
                "totalAmount", invoice.getTotalAmount(),
                "currencyCode", invoice.getCurrencyCode(),
                EventTypes.RECIPIENTS, List.of(invoice.getTenantId().toString())));
        applicationEvents.publishEvent(new InvoiceSubmittedEvent(invoice.getId()));
        return InvoiceDetails.from(invoice);
    }

    @Transactional(readOnly = true)
    public InvoiceDetails get(UUID invoiceId) {
        return InvoiceDetails.from(loadVisible(invoiceId, SecurityUtils.currentUser().tenantId()));
    }

    @Transactional(readOnly = true)
    public PageResponse<InvoiceDetails> list(InvoiceStatus status, UUID purchaseOrderId, int page, int size) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        if (purchaseOrderId != null) {
            return PageResponse.from(invoices.findVisibleForOrder(tenantId, purchaseOrderId,
                    PageRequests.newestFirst(page, size)), InvoiceDetails::from);
        }
        Page<Invoice> result = status == null
                ? invoices.findVisible(tenantId, PageRequests.newestFirst(page, size))
                : invoices.findVisibleByStatus(tenantId, status, PageRequests.newestFirst(page, size));
        return PageResponse.from(result, InvoiceDetails::from);
    }

    // ---- Facade -----------------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public InvoiceView getForCustomer(UUID invoiceId, UUID customerTenantId) {
        Invoice invoice = invoices.findById(invoiceId).filter(i -> i.getTenantId().equals(customerTenantId))
                .orElseThrow(() -> new NotFoundException("Invoice", invoiceId));
        return toView(invoice);
    }

    @Override
    @Transactional(readOnly = true)
    public InvoiceView getById(UUID invoiceId) {
        return toView(invoices.findById(invoiceId).orElseThrow(() -> new NotFoundException("Invoice", invoiceId)));
    }

    @Override
    @Transactional
    public void changeStatus(UUID invoiceId, InvoiceStatus target) {
        Invoice invoice = invoices.findById(invoiceId).orElseThrow(() -> new NotFoundException("Invoice", invoiceId));
        InvoiceStatus previous = invoice.getStatus();
        if (previous == target) {
            return;
        }
        invoice.transitionTo(target);
        audit.record(invoice.getTenantId(), ENTITY, invoice.getId(), "STATUS_CHANGED",
                Payloads.of("status", previous), Payloads.of("status", target));
        if (target == InvoiceStatus.APPROVED || target == InvoiceStatus.REJECTED || target == InvoiceStatus.MATCHED
                || target == InvoiceStatus.DISCREPANCY) {
            events.publish(EventTypes.INVOICE_VALIDATED, invoice.getTenantId(), ENTITY, invoice.getId(), Payloads.of(
                    "invoiceNumber", invoice.getInvoiceNumber(),
                    "status", target.name(),
                    EventTypes.RECIPIENTS, List.of(invoice.getSupplierTenantId().toString())));
        } else if (target == InvoiceStatus.EXPORTED) {
            events.publish(EventTypes.INVOICE_EXPORTED, invoice.getTenantId(), ENTITY, invoice.getId(),
                    Payloads.of("invoiceNumber", invoice.getInvoiceNumber()));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Map<UUID, BigDecimal> quantitiesInvoicedElsewhere(UUID purchaseOrderId, UUID excludeInvoiceId) {
        Map<UUID, BigDecimal> result = new HashMap<>();
        for (Object[] row : invoices.sumInvoicedQuantities(purchaseOrderId, excludeInvoiceId,
                EnumSet.of(InvoiceStatus.REJECTED))) {
            result.put((UUID) row[0], (BigDecimal) row[1]);
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean hasPossibleDuplicate(UUID invoiceId) {
        Invoice invoice = invoices.findById(invoiceId).orElseThrow(() -> new NotFoundException("Invoice", invoiceId));
        return invoices.countPossibleDuplicates(invoice.getTenantId(), invoice.getSupplierTenantId(), invoice.getId(),
                invoice.getInvoiceDate(), invoice.getTotalAmount()) > 0;
    }

    @Override
    @Transactional(readOnly = true)
    public List<InvoiceView> findApprovedForExport(UUID customerTenantId) {
        return invoices.findByTenantIdAndStatusOrderByCreatedAtAsc(customerTenantId, InvoiceStatus.APPROVED).stream()
                .map(InvoiceService::toView).toList();
    }

    // ---- Internals ---------------------------------------------------------------------------

    /**
     * Links an invoice line to an order line by explicit id, or by item code when that is unambiguous.
     * Unmatched lines are kept (with no order line) and flagged by reconciliation.
     */
    private static UUID resolveOrderLine(PurchaseOrderView po, InvoiceLineCommand line) {
        // Note: the simple name LineView in this class is InvoiceFacade.LineView (inherited member type).
        if (line.purchaseOrderItemId() != null) {
            return po.item(line.purchaseOrderItemId()).map(PurchaseOrderFacade.LineView::id)
                    .orElseThrow(() -> new BusinessRuleException("unknown-order-line",
                            "Line " + line.purchaseOrderItemId() + " is not on this purchase order."));
        }
        List<PurchaseOrderFacade.LineView> byCode = po.items().stream()
                .filter(item -> item.itemCode().equalsIgnoreCase(line.itemCode().trim())).toList();
        return byCode.size() == 1 ? byCode.get(0).id() : null;
    }

    private Invoice loadVisible(UUID invoiceId, UUID tenantId) {
        return invoices.findById(invoiceId).filter(i -> i.isVisibleTo(tenantId))
                .orElseThrow(() -> new NotFoundException("Invoice", invoiceId));
    }

    private static InvoiceView toView(Invoice invoice) {
        return new InvoiceView(invoice.getId(), invoice.getTenantId(), invoice.getSupplierTenantId(),
                invoice.getPurchaseOrderId(), invoice.getInvoiceNumber(), invoice.getInvoiceDate(),
                invoice.getCurrencyCode(), invoice.getSubtotal(), invoice.getTaxAmount(), invoice.getTotalAmount(),
                invoice.getStatus(), invoice.getItems().stream().map(InvoiceService::toLineView).toList());
    }

    private static LineView toLineView(InvoiceItem item) {
        return new LineView(item.getLineNumber(), item.getPurchaseOrderItemId(), item.getItemCode(),
                item.getDescription(), item.getQuantity(), item.getUnitPrice(), item.getTaxRate(), item.getLineTotal(),
                item.getTaxAmount());
    }
}
