package com.mineflow.reconciliation.application;

import java.math.BigDecimal;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;

import com.mineflow.audit.application.AuditService;
import com.mineflow.common.events.DomainEventPublisher;
import com.mineflow.common.events.EventTypes;
import com.mineflow.common.exception.BusinessRuleException;
import com.mineflow.common.exception.NotFoundException;
import com.mineflow.common.response.PageRequests;
import com.mineflow.common.response.PageResponse;
import com.mineflow.common.security.CurrentUser;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.util.Payloads;
import com.mineflow.invoicing.application.InvoiceFacade;
import com.mineflow.invoicing.application.InvoiceFacade.InvoiceView;
import com.mineflow.invoicing.domain.InvoiceStatus;
import com.mineflow.procurement.application.PurchaseOrderFacade;
import com.mineflow.procurement.application.PurchaseOrderFacade.PurchaseOrderView;
import com.mineflow.reconciliation.domain.DiscrepancyStatus;
import com.mineflow.reconciliation.domain.Reconciliation;
import com.mineflow.reconciliation.domain.Reconciliation.Decision;
import com.mineflow.reconciliation.domain.ReconciliationSettings;
import com.mineflow.reconciliation.domain.ReconciliationStatus;
import com.mineflow.reconciliation.domain.ThreeWayMatcher;
import com.mineflow.reconciliation.domain.ThreeWayMatcher.Finding;
import com.mineflow.reconciliation.infrastructure.DiscrepancyRepository;
import com.mineflow.reconciliation.infrastructure.ReconciliationRepository;
import com.mineflow.reconciliation.infrastructure.ReconciliationSettingsRepository;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Three-way reconciliation of purchase order, goods received and supplier invoice.
 * Automatic approval only happens when the customer has explicitly enabled it for matched invoices.
 */
@Service
public class ReconciliationService {

    private static final String ENTITY = "Reconciliation";

    private final ReconciliationRepository reconciliations;
    private final DiscrepancyRepository discrepancies;
    private final ReconciliationSettingsRepository settingsRepository;
    private final InvoiceFacade invoices;
    private final PurchaseOrderFacade purchaseOrders;
    private final AuditService audit;
    private final DomainEventPublisher events;
    private final ThreeWayMatcher matcher = new ThreeWayMatcher();

    public ReconciliationService(ReconciliationRepository reconciliations, DiscrepancyRepository discrepancies,
                                 ReconciliationSettingsRepository settingsRepository, InvoiceFacade invoices,
                                 PurchaseOrderFacade purchaseOrders, AuditService audit, DomainEventPublisher events) {
        this.reconciliations = reconciliations;
        this.discrepancies = discrepancies;
        this.settingsRepository = settingsRepository;
        this.invoices = invoices;
        this.purchaseOrders = purchaseOrders;
        this.audit = audit;
        this.events = events;
    }

    public record SettingsView(UUID tenantId, BigDecimal priceTolerancePercent, BigDecimal quantityTolerancePercent,
                               BigDecimal amountTolerance, boolean autoApproveMatched) {

        static SettingsView from(ReconciliationSettings settings) {
            return new SettingsView(settings.getTenantId(), settings.getPriceTolerancePercent(),
                    settings.getQuantityTolerancePercent(), settings.getAmountTolerance(),
                    settings.isAutoApproveMatched());
        }
    }

    @Transactional
    public ReconciliationDetails reconcile(UUID invoiceId) {
        CurrentUser user = SecurityUtils.currentUser();
        InvoiceView invoice = invoices.getForCustomer(invoiceId, user.tenantId());
        return ReconciliationDetails.from(run(invoice, user.userId()));
    }

    /** Invoked after an invoice is submitted. Runs without a user (system actor). */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void reconcileAutomatically(UUID invoiceId) {
        InvoiceView invoice = invoices.getById(invoiceId);
        if (invoice.status() == InvoiceStatus.RECEIVED) {
            run(invoice, null);
        }
    }

    @Transactional
    public ReconciliationDetails resolve(UUID reconciliationId, Decision decision, String comment) {
        CurrentUser user = SecurityUtils.currentUser();
        Reconciliation reconciliation = reconciliations.findById(reconciliationId)
                .filter(r -> r.getTenantId().equals(user.tenantId()))
                .orElseThrow(() -> new NotFoundException("Reconciliation", reconciliationId));
        ReconciliationStatus previous = reconciliation.getStatus();
        reconciliation.resolve(decision, user.userId(), comment);
        invoices.changeStatus(reconciliation.getInvoiceId(),
                decision == Decision.APPROVE ? InvoiceStatus.APPROVED : InvoiceStatus.REJECTED);
        audit.record(reconciliation.getTenantId(), ENTITY, reconciliation.getId(), "RESOLVED",
                Payloads.of("status", previous),
                Payloads.of("status", reconciliation.getStatus(), "decision", decision, "comment", comment));
        events.publish(EventTypes.RECONCILIATION_COMPLETED, reconciliation.getTenantId(), ENTITY,
                reconciliation.getId(), Payloads.of(
                        "invoiceId", reconciliation.getInvoiceId().toString(),
                        "status", reconciliation.getStatus().name(),
                        EventTypes.RECIPIENTS, List.of(reconciliation.getTenantId().toString(),
                                reconciliation.getSupplierTenantId().toString())));
        return ReconciliationDetails.from(reconciliation);
    }

    @Transactional(readOnly = true)
    public ReconciliationDetails get(UUID reconciliationId) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        return reconciliations.findById(reconciliationId).filter(r -> r.isVisibleTo(tenantId))
                .map(ReconciliationDetails::from)
                .orElseThrow(() -> new NotFoundException("Reconciliation", reconciliationId));
    }

    @Transactional(readOnly = true)
    public ReconciliationDetails latestForInvoice(UUID invoiceId) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        return reconciliations.findFirstByInvoiceIdOrderByPerformedAtDesc(invoiceId)
                .filter(r -> r.isVisibleTo(tenantId))
                .map(ReconciliationDetails::from)
                .orElseThrow(() -> new NotFoundException("Reconciliation for invoice", invoiceId));
    }

    @Transactional(readOnly = true)
    public PageResponse<ReconciliationDetails.Discrepancy> listDiscrepancies(DiscrepancyStatus status, int page,
                                                                             int size) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        return PageResponse.from(discrepancies.findByTenantIdAndStatus(tenantId,
                        status == null ? DiscrepancyStatus.OPEN : status,
                        PageRequests.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))),
                ReconciliationDetails.Discrepancy::from);
    }

    @Transactional(readOnly = true)
    public SettingsView getSettings() {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        return SettingsView.from(settingsFor(tenantId));
    }

    @Transactional
    public SettingsView updateSettings(BigDecimal pricePercent, BigDecimal quantityPercent, BigDecimal amount,
                                       boolean autoApprove) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        ReconciliationSettings settings = settingsRepository.findById(tenantId)
                .orElseGet(() -> ReconciliationSettings.defaultsFor(tenantId));
        SettingsView before = SettingsView.from(settings);
        settings.update(pricePercent, quantityPercent, amount, autoApprove);
        settings = settingsRepository.save(settings);
        audit.record(tenantId, "ReconciliationSettings", tenantId, "UPDATED",
                Payloads.of("priceTolerancePercent", before.priceTolerancePercent(),
                        "quantityTolerancePercent", before.quantityTolerancePercent(),
                        "amountTolerance", before.amountTolerance(),
                        "autoApproveMatched", before.autoApproveMatched()),
                Payloads.of("priceTolerancePercent", settings.getPriceTolerancePercent(),
                        "quantityTolerancePercent", settings.getQuantityTolerancePercent(),
                        "amountTolerance", settings.getAmountTolerance(),
                        "autoApproveMatched", settings.isAutoApproveMatched()));
        return SettingsView.from(settings);
    }

    // ---- Internals ---------------------------------------------------------------------------

    private Reconciliation run(InvoiceView invoice, UUID actorUserId) {
        if (!invoice.status().isReconcilable()) {
            throw new BusinessRuleException("invoice-not-reconcilable",
                    "An invoice in status " + invoice.status() + " cannot be reconciled.");
        }
        for (Reconciliation previous : reconciliations.findByInvoiceIdAndStatusIn(invoice.id(),
                EnumSet.of(ReconciliationStatus.MATCHED, ReconciliationStatus.EXCEPTIONS))) {
            previous.supersede();
        }
        invoices.changeStatus(invoice.id(), InvoiceStatus.VALIDATING);

        PurchaseOrderView po = purchaseOrders.getVisible(invoice.purchaseOrderId(), invoice.tenantId());
        ReconciliationSettings settings = settingsFor(invoice.tenantId());
        List<Finding> findings = matcher.match(toOrderSnapshot(po), toInvoiceSnapshot(invoice),
                invoices.quantitiesInvoicedElsewhere(po.id(), invoice.id()),
                invoices.hasPossibleDuplicate(invoice.id()), settings.toTolerances());

        Reconciliation reconciliation = reconciliations.save(new Reconciliation(invoice.tenantId(), invoice.id(),
                po.id(), invoice.supplierTenantId(), actorUserId, findings));
        audit.record(invoice.tenantId(), ENTITY, reconciliation.getId(), "PERFORMED", null, Payloads.of(
                "invoiceId", invoice.id(), "status", reconciliation.getStatus(),
                "discrepancyTypes", findings.stream().map(f -> f.type().name()).distinct().toList(),
                "automatic", actorUserId == null));

        List<String> recipients = List.of(invoice.tenantId().toString(), invoice.supplierTenantId().toString());
        if (findings.isEmpty()) {
            invoices.changeStatus(invoice.id(), InvoiceStatus.MATCHED);
            if (settings.isAutoApproveMatched()) {
                invoices.changeStatus(invoice.id(), InvoiceStatus.APPROVED);
                reconciliation.resolve(Decision.APPROVE, null, "Automatically approved: matched within configured rules.");
                audit.record(invoice.tenantId(), ENTITY, reconciliation.getId(), "AUTO_APPROVED", null,
                        Payloads.of("invoiceId", invoice.id()));
            }
            events.publish(EventTypes.RECONCILIATION_COMPLETED, invoice.tenantId(), ENTITY, reconciliation.getId(),
                    Payloads.of("invoiceId", invoice.id().toString(), "invoiceNumber", invoice.invoiceNumber(),
                            "status", reconciliation.getStatus().name(), EventTypes.RECIPIENTS, recipients));
        } else {
            invoices.changeStatus(invoice.id(), InvoiceStatus.DISCREPANCY);
            events.publish(EventTypes.RECONCILIATION_EXCEPTION_RAISED, invoice.tenantId(), ENTITY,
                    reconciliation.getId(), Payloads.of(
                            "invoiceId", invoice.id().toString(),
                            "invoiceNumber", invoice.invoiceNumber(),
                            "discrepancyTypes", findings.stream().map(f -> f.type().name()).distinct().toList(),
                            EventTypes.RECIPIENTS, recipients));
        }
        return reconciliation;
    }

    private ReconciliationSettings settingsFor(UUID tenantId) {
        return settingsRepository.findById(tenantId).orElseGet(() -> ReconciliationSettings.defaultsFor(tenantId));
    }

    private static ThreeWayMatcher.OrderSnapshot toOrderSnapshot(PurchaseOrderView po) {
        return new ThreeWayMatcher.OrderSnapshot(po.supplierTenantId(), po.currencyCode(), po.items().stream()
                .map(line -> new ThreeWayMatcher.OrderLine(line.id(), line.lineNumber(), line.itemCode(),
                        line.quantity(), line.unitPrice(), line.taxRate(), line.quantityReceived()))
                .toList());
    }

    private static ThreeWayMatcher.InvoiceSnapshot toInvoiceSnapshot(InvoiceView invoice) {
        return new ThreeWayMatcher.InvoiceSnapshot(invoice.supplierTenantId(), invoice.currencyCode(),
                invoice.subtotal(), invoice.taxAmount(), invoice.totalAmount(), invoice.lines().stream()
                .map(line -> new ThreeWayMatcher.InvoiceLine(line.lineNumber(), line.purchaseOrderItemId(),
                        line.itemCode(), line.quantity(), line.unitPrice(), line.taxRate(), line.lineTotal(),
                        line.taxAmount()))
                .toList());
    }
}
