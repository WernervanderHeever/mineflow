package com.mineflow.procurement.application;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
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
import com.mineflow.procurement.domain.PurchaseOrder;
import com.mineflow.procurement.domain.PurchaseOrderItem;
import com.mineflow.procurement.domain.PurchaseOrderStatus;
import com.mineflow.procurement.infrastructure.PurchaseOrderRepository;
import com.mineflow.tenant.application.TenantDirectory;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Purchase order use cases. Every state change validates state, permissions and the organisation
 * relationship, persists, records an audit event and writes a domain event to the outbox.
 */
@Service
public class PurchaseOrderService implements PurchaseOrderFacade {

    public static final String SOURCE_API = "API";
    private static final int MAX_LINES = 500;

    private final PurchaseOrderRepository orders;
    private final TenantDirectory tenantDirectory;
    private final AuditService audit;
    private final DomainEventPublisher events;

    public PurchaseOrderService(PurchaseOrderRepository orders, TenantDirectory tenantDirectory, AuditService audit,
                                DomainEventPublisher events) {
        this.orders = orders;
        this.tenantDirectory = tenantDirectory;
        this.audit = audit;
        this.events = events;
    }

    // ---- Customer (buyer) operations ---------------------------------------------------------

    @Transactional
    public PurchaseOrderDetails create(PurchaseOrderCommand command) {
        CurrentUser user = SecurityUtils.currentUser();
        return PurchaseOrderDetails.from(createInternal(user.tenantId(), user.userId(), SOURCE_API, command));
    }

    @Transactional
    public PurchaseOrderDetails update(UUID id, PurchaseOrderCommand command) {
        CurrentUser user = SecurityUtils.currentUser();
        PurchaseOrder po = loadForCustomer(id, user.tenantId());
        validateLines(command.lines());
        tenantDirectory.requireActiveRelationship(user.tenantId(), command.supplierTenantId());
        if (orders.existsByTenantIdAndOrderNumberAndIdNot(user.tenantId(), command.orderNumber(), id)) {
            throw new ConflictException("duplicate-order-number",
                    "Order number " + command.orderNumber() + " is already in use.");
        }
        Map<String, Object> before = snapshot(po);
        po.updateHeader(command.supplierTenantId(), command.orderNumber(), command.orderDate(), command.currencyCode());
        po.clearItems();
        // Flush the orphan removals first so re-used line numbers do not hit the unique constraint.
        orders.saveAndFlush(po);
        addLines(po, command.lines());
        audit.record(po.getTenantId(), "PurchaseOrder", po.getId(), "UPDATED", before, snapshot(po));
        return PurchaseOrderDetails.from(po);
    }

    @Transactional
    public PurchaseOrderDetails submit(UUID id) {
        CurrentUser user = SecurityUtils.currentUser();
        PurchaseOrder po = loadForCustomer(id, user.tenantId());
        tenantDirectory.requireActiveRelationship(po.getTenantId(), po.getSupplierTenantId());
        PurchaseOrderStatus previous = po.getStatus();
        po.submit();
        recordTransition(po, previous, EventTypes.PURCHASE_ORDER_SUBMITTED, po.getSupplierTenantId());
        return PurchaseOrderDetails.from(po);
    }

    @Transactional
    public PurchaseOrderDetails cancel(UUID id, String reason) {
        CurrentUser user = SecurityUtils.currentUser();
        PurchaseOrder po = loadForCustomer(id, user.tenantId());
        PurchaseOrderStatus previous = po.getStatus();
        po.cancel(reason);
        recordTransition(po, previous, EventTypes.PURCHASE_ORDER_CANCELLED,
                previous == PurchaseOrderStatus.DRAFT ? null : po.getSupplierTenantId());
        return PurchaseOrderDetails.from(po);
    }

    @Transactional
    public PurchaseOrderDetails close(UUID id, String reason) {
        CurrentUser user = SecurityUtils.currentUser();
        PurchaseOrder po = loadForCustomer(id, user.tenantId());
        PurchaseOrderStatus previous = po.getStatus();
        po.close(reason);
        recordTransition(po, previous, EventTypes.PURCHASE_ORDER_CLOSED, po.getSupplierTenantId());
        return PurchaseOrderDetails.from(po);
    }

    // ---- Supplier operations -----------------------------------------------------------------

    @Transactional
    public PurchaseOrderDetails confirm(UUID id, boolean accepted, String supplierReference,
                                        java.time.LocalDate estimatedDeliveryDate, String comments) {
        CurrentUser user = SecurityUtils.currentUser();
        PurchaseOrder po = loadForSupplier(id, user.tenantId());
        tenantDirectory.requireActiveRelationship(po.getTenantId(), po.getSupplierTenantId());
        PurchaseOrderStatus previous = po.getStatus();
        if (accepted) {
            po.acknowledge(supplierReference, estimatedDeliveryDate, comments);
            recordTransition(po, previous, EventTypes.PURCHASE_ORDER_CONFIRMED, po.getTenantId());
        } else {
            if (comments == null || comments.isBlank()) {
                throw new BadRequestException("reason-required", "A reason is required when rejecting an order.");
            }
            po.reject(comments);
            recordTransition(po, previous, EventTypes.PURCHASE_ORDER_REJECTED, po.getTenantId());
        }
        return PurchaseOrderDetails.from(po);
    }

    @Transactional
    public PurchaseOrderDetails reject(UUID id, String reason) {
        return confirm(id, false, null, null, reason);
    }

    // ---- Queries -----------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public PurchaseOrderDetails get(UUID id) {
        return PurchaseOrderDetails.from(loadVisible(id, SecurityUtils.currentUser().tenantId()));
    }

    @Transactional(readOnly = true)
    public PageResponse<PurchaseOrderSummary> list(PurchaseOrderStatus status, int page, int size) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        Pageable pageable = PageRequests.newestFirst(page, size);
        Page<PurchaseOrder> result = status == null
                ? orders.findVisible(tenantId, pageable)
                : orders.findVisibleByStatus(tenantId, status, pageable);
        return PageResponse.from(result, PurchaseOrderSummary::from);
    }

    // ---- Facade for other modules ------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public PurchaseOrderView getVisible(UUID purchaseOrderId, UUID organisationId) {
        return toView(loadVisible(purchaseOrderId, organisationId));
    }

    @Override
    @Transactional
    public PurchaseOrderView applyGoodsReceipt(UUID purchaseOrderId, UUID customerTenantId, List<ReceiptLine> lines) {
        PurchaseOrder po = loadForCustomer(purchaseOrderId, customerTenantId);
        PurchaseOrderStatus previous = po.getStatus();
        for (ReceiptLine line : lines) {
            po.applyReceipt(line.purchaseOrderItemId(), line.quantityAccepted(), line.quantityRejected());
        }
        po.refreshReceiptStatus();
        if (po.getStatus() != previous) {
            audit.record(po.getTenantId(), "PurchaseOrder", po.getId(), "STATUS_CHANGED",
                    Payloads.of("status", previous), Payloads.of("status", po.getStatus()));
        }
        return toView(po);
    }

    @Override
    @Transactional
    public ImportResult importOrder(UUID customerTenantId, String sourceSystem, PurchaseOrderCommand command,
                                    boolean submit) {
        if (command.externalReference() != null) {
            Optional<PurchaseOrder> existing = orders.findByTenantIdAndSourceSystemAndExternalReference(
                    customerTenantId, sourceSystem, command.externalReference());
            if (existing.isPresent()) {
                return new ImportResult(existing.get().getId(), false);
            }
        }
        PurchaseOrder po = createInternal(customerTenantId, null, sourceSystem, command);
        if (submit) {
            PurchaseOrderStatus previous = po.getStatus();
            po.submit();
            recordTransition(po, previous, EventTypes.PURCHASE_ORDER_SUBMITTED, po.getSupplierTenantId());
        }
        return new ImportResult(po.getId(), true);
    }

    // ---- Internals ---------------------------------------------------------------------------

    private PurchaseOrder createInternal(UUID tenantId, UUID actorId, String sourceSystem,
                                         PurchaseOrderCommand command) {
        validateLines(command.lines());
        tenantDirectory.requireActiveRelationship(tenantId, command.supplierTenantId());
        if (command.externalReference() != null && orders.findByTenantIdAndSourceSystemAndExternalReference(
                tenantId, sourceSystem, command.externalReference()).isPresent()) {
            throw new ConflictException("duplicate-purchase-order", "Purchase order with external reference "
                    + command.externalReference() + " from " + sourceSystem + " has already been imported.");
        }
        if (orders.existsByTenantIdAndOrderNumber(tenantId, command.orderNumber())) {
            throw new ConflictException("duplicate-order-number",
                    "Order number " + command.orderNumber() + " is already in use.");
        }
        PurchaseOrder po = new PurchaseOrder(tenantId, command.supplierTenantId(), sourceSystem,
                command.externalReference(), command.orderNumber(), command.orderDate(), command.currencyCode(),
                actorId);
        addLines(po, command.lines());
        po = orders.save(po);
        audit.record(tenantId, "PurchaseOrder", po.getId(), "CREATED", null, snapshot(po));
        events.publish(EventTypes.PURCHASE_ORDER_CREATED, tenantId, "PurchaseOrder", po.getId(), Payloads.of(
                "orderNumber", po.getOrderNumber(),
                "supplierTenantId", po.getSupplierTenantId().toString(),
                "sourceSystem", sourceSystem,
                "totalAmount", po.getTotalAmount(),
                "currencyCode", po.getCurrencyCode()));
        return po;
    }

    private static void addLines(PurchaseOrder po, List<PurchaseOrderCommand.Line> lines) {
        for (PurchaseOrderCommand.Line line : lines) {
            po.addItem(line.lineNumber(), line.itemCode().trim(), line.description().trim(), line.quantity(),
                    line.unitOfMeasure().trim(), line.unitPrice(), line.taxRate());
        }
    }

    private static void validateLines(List<PurchaseOrderCommand.Line> lines) {
        if (lines == null || lines.isEmpty()) {
            throw new BadRequestException("lines-required", "A purchase order needs at least one line.");
        }
        if (lines.size() > MAX_LINES) {
            throw new BadRequestException("too-many-lines", "A purchase order may have at most " + MAX_LINES + " lines.");
        }
        Set<Integer> seen = new HashSet<>();
        for (PurchaseOrderCommand.Line line : lines) {
            if (!seen.add(line.lineNumber())) {
                throw new BadRequestException("duplicate-line-number", "Line number " + line.lineNumber()
                        + " appears more than once.");
            }
            if (line.quantity() == null || line.quantity().signum() <= 0) {
                throw new BadRequestException("invalid-quantity", "Line " + line.lineNumber()
                        + ": quantity must be greater than zero.");
            }
            if (line.unitPrice() == null || line.unitPrice().signum() < 0) {
                throw new BadRequestException("invalid-price", "Line " + line.lineNumber()
                        + ": unit price cannot be negative.");
            }
        }
    }

    private void recordTransition(PurchaseOrder po, PurchaseOrderStatus previous, String eventType,
                                  UUID recipientTenantId) {
        audit.record(po.getTenantId(), "PurchaseOrder", po.getId(), eventType,
                Payloads.of("status", previous),
                Payloads.of("status", po.getStatus(), "reason", po.getStatusReason(),
                        "supplierReference", po.getSupplierReference()));
        events.publish(eventType, po.getTenantId(), "PurchaseOrder", po.getId(), Payloads.of(
                "orderNumber", po.getOrderNumber(),
                "status", po.getStatus().name(),
                "supplierTenantId", po.getSupplierTenantId().toString(),
                EventTypes.RECIPIENTS, recipientTenantId == null ? List.of() : List.of(recipientTenantId.toString())));
    }

    private PurchaseOrder loadForCustomer(UUID id, UUID tenantId) {
        return orders.findByIdAndTenantId(id, tenantId).orElseThrow(() -> notFoundOrForbidden(id, tenantId));
    }

    private PurchaseOrder loadForSupplier(UUID id, UUID tenantId) {
        return orders.findByIdAndSupplierTenantId(id, tenantId)
                .filter(po -> po.getStatus() != PurchaseOrderStatus.DRAFT)
                .orElseThrow(() -> notFoundOrForbidden(id, tenantId));
    }

    private PurchaseOrder loadVisible(UUID id, UUID tenantId) {
        return orders.findById(id).filter(po -> po.isVisibleTo(tenantId))
                .orElseThrow(() -> new NotFoundException("Purchase order", id));
    }

    /**
     * The counter-party gets 403 (it can see the order but may not perform this action);
     * anyone else gets 404 so that order identifiers cannot be probed across tenants.
     */
    private RuntimeException notFoundOrForbidden(UUID id, UUID tenantId) {
        boolean visible = orders.findById(id).map(po -> po.isVisibleTo(tenantId)).orElse(false);
        if (visible) {
            return new ForbiddenOperationException("Your organisation cannot perform this action on the order.");
        }
        return new NotFoundException("Purchase order", id);
    }

    private static PurchaseOrderView toView(PurchaseOrder po) {
        return new PurchaseOrderView(po.getId(), po.getTenantId(), po.getSupplierTenantId(), po.getOrderNumber(),
                po.getCurrencyCode(), po.getStatus(), po.getSubtotal(), po.getTaxAmount(), po.getTotalAmount(),
                po.getItems().stream().map(PurchaseOrderService::toLineView).toList());
    }

    private static LineView toLineView(PurchaseOrderItem item) {
        return new LineView(item.getId(), item.getLineNumber(), item.getItemCode(), item.getDescription(),
                item.getQuantity(), item.getUnitPrice(), item.getTaxRate(), item.getQuantityReceived(),
                item.getQuantityRejected());
    }

    private static Map<String, Object> snapshot(PurchaseOrder po) {
        return Payloads.of(
                "orderNumber", po.getOrderNumber(),
                "supplierTenantId", po.getSupplierTenantId(),
                "status", po.getStatus(),
                "currencyCode", po.getCurrencyCode(),
                "subtotal", po.getSubtotal(),
                "taxAmount", po.getTaxAmount(),
                "totalAmount", po.getTotalAmount(),
                "lineCount", po.getItems().size());
    }

    static void requireBusinessRule(boolean condition, String type, String message) {
        if (!condition) {
            throw new BusinessRuleException(type, message);
        }
    }
}
