package com.mineflow.inventory.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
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
import com.mineflow.delivery.application.DeliveryFacade;
import com.mineflow.delivery.application.DeliveryFacade.DeliveryView;
import com.mineflow.delivery.domain.DeliveryStatus;
import com.mineflow.inventory.domain.GoodsReceived;
import com.mineflow.inventory.infrastructure.GoodsReceivedRepository;
import com.mineflow.procurement.application.PurchaseOrderFacade;
import com.mineflow.procurement.application.PurchaseOrderFacade.LineView;
import com.mineflow.procurement.application.PurchaseOrderFacade.PurchaseOrderView;
import com.mineflow.procurement.application.PurchaseOrderFacade.ReceiptLine;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Records goods received at the customer's warehouse and updates the purchase order's received
 * quantities in the same transaction.
 */
@Service
public class GoodsReceivedService {

    private final GoodsReceivedRepository receipts;
    private final PurchaseOrderFacade purchaseOrders;
    private final DeliveryFacade deliveries;
    private final AuditService audit;
    private final DomainEventPublisher events;

    public GoodsReceivedService(GoodsReceivedRepository receipts, PurchaseOrderFacade purchaseOrders,
                                DeliveryFacade deliveries, AuditService audit, DomainEventPublisher events) {
        this.receipts = receipts;
        this.purchaseOrders = purchaseOrders;
        this.deliveries = deliveries;
        this.audit = audit;
        this.events = events;
    }

    public record ReceiptLineCommand(UUID purchaseOrderItemId, BigDecimal quantityReceived, BigDecimal quantityRejected,
                                     String rejectionReason) {
    }

    @Transactional
    public GoodsReceivedDetails record(UUID purchaseOrderId, UUID deliveryId, String receiptReference, String notes,
                                       List<ReceiptLineCommand> lines) {
        CurrentUser user = SecurityUtils.currentUser();
        PurchaseOrderView po = purchaseOrders.getVisible(purchaseOrderId, user.tenantId());
        if (!po.tenantId().equals(user.tenantId())) {
            throw new ForbiddenOperationException("Only the receiving organisation can record goods received.");
        }
        if (!po.status().acceptsDeliveries()) {
            throw new BusinessRuleException("order-not-open",
                    "Goods cannot be received against an order in status " + po.status() + ".");
        }
        if (receipts.existsByTenantIdAndReceiptReference(user.tenantId(), receiptReference)) {
            throw new ConflictException("duplicate-receipt-reference",
                    "Receipt reference " + receiptReference + " has already been used.");
        }
        if (lines == null || lines.isEmpty()) {
            throw new BadRequestException("lines-required", "A goods-received record needs at least one line.");
        }

        DeliveryView delivery = null;
        Map<UUID, BigDecimal> alreadyReceivedOnDelivery = new HashMap<>();
        if (deliveryId != null) {
            delivery = deliveries.getForReceipt(deliveryId, user.tenantId());
            if (!delivery.purchaseOrderId().equals(po.id())) {
                throw new BusinessRuleException("delivery-order-mismatch",
                        "The delivery does not belong to this purchase order.");
            }
            if (delivery.status() == DeliveryStatus.CANCELLED || delivery.status() == DeliveryStatus.FAILED) {
                throw new BusinessRuleException("delivery-not-receivable",
                        "Goods cannot be received against a " + delivery.status() + " delivery.");
            }
            for (Object[] row : receipts.sumReceivedForDelivery(deliveryId)) {
                alreadyReceivedOnDelivery.put((UUID) row[0], (BigDecimal) row[1]);
            }
        }

        GoodsReceived grn = new GoodsReceived(po.tenantId(), po.id(), deliveryId, po.supplierTenantId(),
                receiptReference, user.userId(), Instant.now(), notes);
        List<ReceiptLine> applied = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        for (ReceiptLineCommand line : lines) {
            if (!seen.add(line.purchaseOrderItemId())) {
                throw new BadRequestException("duplicate-line", "Each order line may appear only once per receipt.");
            }
            LineView orderLine = po.item(line.purchaseOrderItemId()).orElseThrow(() -> new BusinessRuleException(
                    "unknown-order-line", "Line " + line.purchaseOrderItemId() + " is not on this purchase order."));
            BigDecimal received = zeroIfNull(line.quantityReceived());
            BigDecimal rejected = zeroIfNull(line.quantityRejected());
            if (received.signum() < 0 || rejected.signum() < 0 || received.add(rejected).signum() == 0) {
                throw new BadRequestException("invalid-quantity",
                        "Line " + orderLine.lineNumber() + ": quantities must be non-negative and not both zero.");
            }
            if (rejected.signum() > 0 && (line.rejectionReason() == null || line.rejectionReason().isBlank())) {
                throw new BadRequestException("rejection-reason-required",
                        "Line " + orderLine.lineNumber() + ": a reason is required for rejected quantities.");
            }
            if (received.compareTo(orderLine.outstanding()) > 0) {
                throw new BusinessRuleException("over-receipt", "Line " + orderLine.lineNumber() + ": received "
                        + received + " exceeds the outstanding quantity " + orderLine.outstanding() + ".");
            }
            BigDecimal expected = orderLine.outstanding();
            if (delivery != null) {
                BigDecimal shipped = delivery.quantities().get(orderLine.id());
                if (shipped == null) {
                    throw new BusinessRuleException("item-not-on-delivery",
                            "Line " + orderLine.lineNumber() + " was not shipped on this delivery.");
                }
                BigDecimal remainingOnDelivery = shipped.subtract(
                        alreadyReceivedOnDelivery.getOrDefault(orderLine.id(), BigDecimal.ZERO));
                if (received.add(rejected).compareTo(remainingOnDelivery) > 0) {
                    throw new BusinessRuleException("exceeds-delivery", "Line " + orderLine.lineNumber()
                            + ": received plus rejected exceeds the " + remainingOnDelivery + " units on this delivery.");
                }
                expected = remainingOnDelivery;
            }
            grn.addItem(orderLine.id(), expected, received, rejected,
                    rejected.signum() > 0 ? line.rejectionReason().trim() : null);
            applied.add(new ReceiptLine(orderLine.id(), received, rejected));
        }

        grn = receipts.save(grn);
        PurchaseOrderView updated = purchaseOrders.applyGoodsReceipt(po.id(), user.tenantId(), applied);
        if (delivery != null) {
            deliveries.markArrived(delivery.id(), user.tenantId());
        }

        audit.record(grn.getTenantId(), "GoodsReceived", grn.getId(), "RECORDED", null, Payloads.of(
                "purchaseOrderId", po.id(), "deliveryId", deliveryId, "receiptReference", receiptReference,
                "lineCount", applied.size(), "purchaseOrderStatus", updated.status()));
        events.publish(EventTypes.GOODS_RECEIVED_RECORDED, grn.getTenantId(), "GoodsReceived", grn.getId(),
                Payloads.of(
                        "receiptReference", receiptReference,
                        "purchaseOrderId", po.id().toString(),
                        "orderNumber", po.orderNumber(),
                        "purchaseOrderStatus", updated.status().name(),
                        EventTypes.RECIPIENTS, List.of(po.supplierTenantId().toString())));
        return GoodsReceivedDetails.from(grn);
    }

    @Transactional(readOnly = true)
    public GoodsReceivedDetails get(UUID id) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        return receipts.findById(id)
                .filter(g -> g.getTenantId().equals(tenantId) || g.getSupplierTenantId().equals(tenantId))
                .map(GoodsReceivedDetails::from)
                .orElseThrow(() -> new NotFoundException("Goods-received record", id));
    }

    @Transactional(readOnly = true)
    public PageResponse<GoodsReceivedDetails> list(UUID purchaseOrderId, int page, int size) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        Page<GoodsReceived> result = purchaseOrderId == null
                ? receipts.findVisible(tenantId, PageRequests.newestFirst(page, size))
                : receipts.findVisibleForOrder(tenantId, purchaseOrderId, PageRequests.newestFirst(page, size));
        return PageResponse.from(result, GoodsReceivedDetails::from);
    }

    private static BigDecimal zeroIfNull(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
