package com.mineflow.delivery.application;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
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
import com.mineflow.common.exception.ForbiddenOperationException;
import com.mineflow.common.exception.NotFoundException;
import com.mineflow.common.response.PageRequests;
import com.mineflow.common.response.PageResponse;
import com.mineflow.common.security.CurrentUser;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.util.Hashing;
import com.mineflow.common.util.Payloads;
import com.mineflow.delivery.domain.Delivery;
import com.mineflow.delivery.domain.DeliveryItem;
import com.mineflow.delivery.domain.DeliveryStatus;
import com.mineflow.delivery.infrastructure.DeliveryRepository;
import com.mineflow.document.application.DocumentService;
import com.mineflow.document.application.DocumentService.DocumentContent;
import com.mineflow.document.application.DocumentService.DocumentView;
import com.mineflow.document.domain.DocumentType;
import com.mineflow.procurement.application.PurchaseOrderFacade;
import com.mineflow.procurement.application.PurchaseOrderFacade.LineView;
import com.mineflow.procurement.application.PurchaseOrderFacade.PurchaseOrderView;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class DeliveryService implements DeliveryFacade {

    private static final String ENTITY = "Delivery";
    private static final DateTimeFormatter REFERENCE_DATE = DateTimeFormatter.BASIC_ISO_DATE;

    private final DeliveryRepository deliveries;
    private final PurchaseOrderFacade purchaseOrders;
    private final DocumentService documents;
    private final AuditService audit;
    private final DomainEventPublisher events;

    public DeliveryService(DeliveryRepository deliveries, PurchaseOrderFacade purchaseOrders, DocumentService documents,
                           AuditService audit, DomainEventPublisher events) {
        this.deliveries = deliveries;
        this.purchaseOrders = purchaseOrders;
        this.documents = documents;
        this.audit = audit;
        this.events = events;
    }

    public record DeliveryLine(UUID purchaseOrderItemId, BigDecimal quantity) {
    }

    @Transactional
    public DeliveryDetails create(UUID purchaseOrderId, Instant expectedDate, String carrier, String notes,
                                  List<DeliveryLine> lines) {
        CurrentUser user = SecurityUtils.currentUser();
        PurchaseOrderView po = purchaseOrders.getVisible(purchaseOrderId, user.tenantId());
        if (!po.supplierTenantId().equals(user.tenantId())) {
            throw new ForbiddenOperationException("Only the supplier on the order can schedule deliveries.");
        }
        if (!po.status().acceptsDeliveries()) {
            throw new BusinessRuleException("order-not-open",
                    "Deliveries cannot be scheduled for an order in status " + po.status() + ".");
        }
        if (lines == null || lines.isEmpty()) {
            throw new BadRequestException("lines-required", "A delivery needs at least one line.");
        }

        Map<UUID, BigDecimal> shipped = shippedByLine(po.id());
        Set<UUID> seen = new HashSet<>();
        Delivery delivery = new Delivery(po.tenantId(), po.id(), user.tenantId(), newReference(user.tenantId()),
                expectedDate, carrier, notes);
        for (DeliveryLine line : lines) {
            if (!seen.add(line.purchaseOrderItemId())) {
                throw new BadRequestException("duplicate-line", "Each order line may appear only once per delivery.");
            }
            LineView orderLine = po.item(line.purchaseOrderItemId()).orElseThrow(() -> new BusinessRuleException(
                    "unknown-order-line", "Line " + line.purchaseOrderItemId() + " is not on this purchase order."));
            if (line.quantity() == null || line.quantity().signum() <= 0) {
                throw new BadRequestException("invalid-quantity", "Delivery quantities must be greater than zero.");
            }
            // Rejected goods may be replaced, so they are added back to what can still be shipped.
            BigDecimal shippable = orderLine.quantity().add(orderLine.quantityRejected())
                    .subtract(shipped.getOrDefault(orderLine.id(), BigDecimal.ZERO));
            if (line.quantity().compareTo(shippable) > 0) {
                throw new BusinessRuleException("over-shipment", "Line " + orderLine.lineNumber() + ": quantity "
                        + line.quantity() + " exceeds the remaining shippable quantity " + shippable.max(BigDecimal.ZERO) + ".");
            }
            delivery.addItem(orderLine.id(), line.quantity());
        }
        delivery = deliveries.save(delivery);
        audit.record(delivery.getTenantId(), ENTITY, delivery.getId(), "CREATED", null,
                Payloads.of("purchaseOrderId", po.id(), "deliveryReference", delivery.getDeliveryReference(),
                        "lineCount", delivery.getItems().size()));
        publish(EventTypes.DELIVERY_CREATED, delivery, po.orderNumber());
        return DeliveryDetails.from(delivery);
    }

    @Transactional
    public DeliveryDetails dispatch(UUID deliveryId) {
        CurrentUser user = SecurityUtils.currentUser();
        Delivery delivery = loadVisible(deliveryId, user.tenantId());
        requireSupplier(delivery, user);
        DeliveryStatus previous = delivery.getStatus();
        delivery.dispatch(Instant.now());
        recordTransition(delivery, previous, EventTypes.DELIVERY_DISPATCHED);
        return DeliveryDetails.from(delivery);
    }

    @Transactional
    public DeliveryDetails confirmDelivery(UUID deliveryId, Instant deliveredAt, boolean partial) {
        CurrentUser user = SecurityUtils.currentUser();
        Delivery delivery = loadVisible(deliveryId, user.tenantId());
        DeliveryStatus previous = delivery.getStatus();
        delivery.markDelivered(deliveredAt == null ? Instant.now() : deliveredAt, partial);
        recordTransition(delivery, previous, EventTypes.DELIVERY_COMPLETED);
        return DeliveryDetails.from(delivery);
    }

    @Transactional
    public DeliveryDetails cancel(UUID deliveryId, String reason) {
        CurrentUser user = SecurityUtils.currentUser();
        Delivery delivery = loadVisible(deliveryId, user.tenantId());
        requireSupplier(delivery, user);
        DeliveryStatus previous = delivery.getStatus();
        delivery.cancel(reason);
        recordTransition(delivery, previous, EventTypes.DELIVERY_CANCELLED);
        return DeliveryDetails.from(delivery);
    }

    @Transactional(readOnly = true)
    public DeliveryDetails get(UUID deliveryId) {
        return DeliveryDetails.from(loadVisible(deliveryId, SecurityUtils.currentUser().tenantId()));
    }

    @Transactional(readOnly = true)
    public PageResponse<DeliveryDetails> list(UUID purchaseOrderId, int page, int size) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        Page<Delivery> result = purchaseOrderId == null
                ? deliveries.findVisible(tenantId, PageRequests.newestFirst(page, size))
                : deliveries.findVisibleForOrder(tenantId, purchaseOrderId, PageRequests.newestFirst(page, size));
        return PageResponse.from(result, DeliveryDetails::from);
    }

    // ---- Documents (proof of delivery etc.) ---------------------------------------------------

    @Transactional
    public DocumentView uploadDocument(UUID deliveryId, DocumentType type, MultipartFile file) {
        Delivery delivery = loadVisible(deliveryId, SecurityUtils.currentUser().tenantId());
        return documents.store(delivery.getTenantId(), ENTITY, delivery.getId(), type, file);
    }

    @Transactional(readOnly = true)
    public List<DocumentView> listDocuments(UUID deliveryId) {
        Delivery delivery = loadVisible(deliveryId, SecurityUtils.currentUser().tenantId());
        return documents.list(delivery.getTenantId(), ENTITY, delivery.getId());
    }

    @Transactional(readOnly = true)
    public DocumentContent downloadDocument(UUID deliveryId, UUID documentId) {
        Delivery delivery = loadVisible(deliveryId, SecurityUtils.currentUser().tenantId());
        return documents.load(documentId, delivery.getTenantId(), ENTITY, delivery.getId());
    }

    // ---- Facade -----------------------------------------------------------------------------

    @Override
    @Transactional(readOnly = true)
    public DeliveryView getForReceipt(UUID deliveryId, UUID customerTenantId) {
        Delivery delivery = deliveries.findById(deliveryId)
                .filter(d -> d.getTenantId().equals(customerTenantId))
                .orElseThrow(() -> new NotFoundException("Delivery", deliveryId));
        Map<UUID, BigDecimal> quantities = new HashMap<>();
        for (DeliveryItem item : delivery.getItems()) {
            quantities.put(item.getPurchaseOrderItemId(), item.getQuantity());
        }
        return new DeliveryView(delivery.getId(), delivery.getPurchaseOrderId(), delivery.getStatus(), quantities);
    }

    @Override
    @Transactional
    public void markArrived(UUID deliveryId, UUID customerTenantId) {
        Delivery delivery = deliveries.findById(deliveryId)
                .filter(d -> d.getTenantId().equals(customerTenantId))
                .orElseThrow(() -> new NotFoundException("Delivery", deliveryId));
        if (!delivery.getStatus().hasArrived()) {
            DeliveryStatus previous = delivery.getStatus();
            delivery.markDelivered(Instant.now(), false);
            recordTransition(delivery, previous, EventTypes.DELIVERY_COMPLETED);
        }
    }

    // ---- Internals ---------------------------------------------------------------------------

    private Map<UUID, BigDecimal> shippedByLine(UUID purchaseOrderId) {
        Map<UUID, BigDecimal> shipped = new HashMap<>();
        for (Object[] row : deliveries.sumShippedByLine(purchaseOrderId,
                EnumSet.of(DeliveryStatus.FAILED, DeliveryStatus.CANCELLED))) {
            shipped.put((UUID) row[0], (BigDecimal) row[1]);
        }
        return shipped;
    }

    private String newReference(UUID supplierTenantId) {
        String date = LocalDate.now(ZoneOffset.UTC).format(REFERENCE_DATE);
        for (int attempt = 0; attempt < 5; attempt++) {
            String candidate = "DLV-" + date + "-" + Hashing.randomAlphanumeric(6);
            if (!deliveries.existsBySupplierTenantIdAndDeliveryReference(supplierTenantId, candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Could not generate a unique delivery reference");
    }

    private Delivery loadVisible(UUID deliveryId, UUID tenantId) {
        return deliveries.findById(deliveryId).filter(d -> d.isVisibleTo(tenantId))
                .orElseThrow(() -> new NotFoundException("Delivery", deliveryId));
    }

    private static void requireSupplier(Delivery delivery, CurrentUser user) {
        if (!delivery.getSupplierTenantId().equals(user.tenantId())) {
            throw new ForbiddenOperationException("Only the supplier can perform this delivery action.");
        }
    }

    private void recordTransition(Delivery delivery, DeliveryStatus previous, String eventType) {
        audit.record(delivery.getTenantId(), ENTITY, delivery.getId(), eventType,
                Payloads.of("status", previous), Payloads.of("status", delivery.getStatus()));
        publish(eventType, delivery, null);
    }

    private void publish(String eventType, Delivery delivery, String orderNumber) {
        events.publish(eventType, delivery.getTenantId(), ENTITY, delivery.getId(), Payloads.of(
                "deliveryReference", delivery.getDeliveryReference(),
                "purchaseOrderId", delivery.getPurchaseOrderId().toString(),
                "orderNumber", orderNumber,
                "status", delivery.getStatus().name(),
                EventTypes.RECIPIENTS, List.of(delivery.getTenantId().toString(),
                        delivery.getSupplierTenantId().toString())));
    }
}
