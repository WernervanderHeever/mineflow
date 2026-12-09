package com.mineflow.integration.application;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mineflow.audit.application.AuditService;
import com.mineflow.common.events.DomainEventPublisher;
import com.mineflow.common.events.EventTypes;
import com.mineflow.common.exception.ApiException;
import com.mineflow.common.exception.BadRequestException;
import com.mineflow.common.exception.BusinessRuleException;
import com.mineflow.common.exception.ConflictException;
import com.mineflow.common.exception.NotFoundException;
import com.mineflow.common.response.PageRequests;
import com.mineflow.common.response.PageResponse;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.util.Payloads;
import com.mineflow.integration.application.connector.CanonicalPurchaseOrder;
import com.mineflow.integration.application.connector.ConnectionTestResult;
import com.mineflow.integration.application.connector.ConnectorContext;
import com.mineflow.integration.application.connector.ConnectorRegistry;
import com.mineflow.integration.application.connector.ExternalSystemConnector;
import com.mineflow.integration.application.connector.InvoiceExportTarget;
import com.mineflow.integration.application.connector.InvoiceExportTarget.ExportFile;
import com.mineflow.integration.application.connector.PurchaseOrderBatch;
import com.mineflow.integration.application.connector.PurchaseOrderFileSource;
import com.mineflow.integration.application.connector.PurchaseOrderSource;
import com.mineflow.integration.domain.ExternalIdMapping;
import com.mineflow.integration.domain.Integration;
import com.mineflow.integration.domain.IntegrationEnums.Capability;
import com.mineflow.integration.domain.IntegrationEnums.Environment;
import com.mineflow.integration.domain.IntegrationEnums.IntegrationStatus;
import com.mineflow.integration.domain.IntegrationEnums.RunOperation;
import com.mineflow.integration.domain.IntegrationEnums.RunStatus;
import com.mineflow.integration.domain.IntegrationEnums.RunTrigger;
import com.mineflow.integration.domain.IntegrationEnums.SystemType;
import com.mineflow.integration.domain.IntegrationRun;
import com.mineflow.integration.infrastructure.CredentialEncryptor;
import com.mineflow.integration.infrastructure.ExternalIdMappingRepository;
import com.mineflow.integration.infrastructure.IntegrationRepository;
import com.mineflow.integration.infrastructure.IntegrationRunRepository;
import com.mineflow.invoicing.application.InvoiceFacade;
import com.mineflow.invoicing.application.InvoiceFacade.InvoiceView;
import com.mineflow.invoicing.domain.InvoiceStatus;
import com.mineflow.procurement.application.PurchaseOrderCommand;
import com.mineflow.procurement.application.PurchaseOrderFacade;
import com.mineflow.procurement.application.PurchaseOrderFacade.ImportResult;
import com.mineflow.tenant.application.TenantDirectory;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

/**
 * Orchestrates integrations. Deliberately not @Transactional at method level: each imported record
 * runs in its own transaction so one bad record does not roll back the others, and run history is
 * persisted even when the run fails.
 */
@Service
public class IntegrationService {

    private static final Logger log = LoggerFactory.getLogger(IntegrationService.class);
    private static final String PO_ENTITY = "PurchaseOrder";

    private final IntegrationRepository integrations;
    private final IntegrationRunRepository runs;
    private final ExternalIdMappingRepository mappings;
    private final ConnectorRegistry connectors;
    private final CredentialEncryptor encryptor;
    private final PurchaseOrderFacade purchaseOrders;
    private final InvoiceFacade invoices;
    private final TenantDirectory tenantDirectory;
    private final AuditService audit;
    private final DomainEventPublisher events;
    private final TransactionTemplate tx;

    public IntegrationService(IntegrationRepository integrations, IntegrationRunRepository runs,
                              ExternalIdMappingRepository mappings, ConnectorRegistry connectors,
                              CredentialEncryptor encryptor, PurchaseOrderFacade purchaseOrders,
                              InvoiceFacade invoices, TenantDirectory tenantDirectory, AuditService audit,
                              DomainEventPublisher events, PlatformTransactionManager transactionManager) {
        this.integrations = integrations;
        this.runs = runs;
        this.mappings = mappings;
        this.connectors = connectors;
        this.encryptor = encryptor;
        this.purchaseOrders = purchaseOrders;
        this.invoices = invoices;
        this.tenantDirectory = tenantDirectory;
        this.audit = audit;
        this.events = events;
        this.tx = new TransactionTemplate(transactionManager);
        this.tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public record IntegrationView(UUID id, SystemType systemType, String integrationName, Environment environment,
                                  Map<String, String> configuration, boolean hasCredentials,
                                  Set<Capability> capabilities, Integer syncFrequencyMinutes,
                                  IntegrationStatus status, Instant lastRunAt, String lastRunStatus,
                                  Instant lastSuccessAt, Instant createdAt) {

        static IntegrationView from(Integration integration) {
            return new IntegrationView(integration.getId(), integration.getSystemType(),
                    integration.getIntegrationName(), integration.getEnvironment(), integration.getConfiguration(),
                    integration.getEncryptedCredentials() != null, integration.getCapabilities(),
                    integration.getSyncFrequencyMinutes(), integration.getStatus(), integration.getLastRunAt(),
                    integration.getLastRunStatus(), integration.getLastSuccessAt(), integration.getCreatedAt());
        }
    }

    public record RunView(UUID id, RunOperation operation, RunTrigger trigger, RunStatus status, int recordsProcessed,
                          int recordsSucceeded, int recordsSkipped, int recordsFailed, String message,
                          Instant startedAt, Instant finishedAt) {

        static RunView from(IntegrationRun run) {
            return new RunView(run.getId(), run.getOperation(), run.getTriggerType(), run.getStatus(),
                    run.getRecordsProcessed(), run.getRecordsSucceeded(), run.getRecordsSkipped(),
                    run.getRecordsFailed(), run.getMessage(), run.getStartedAt(), run.getFinishedAt());
        }
    }

    public record ExportResult(RunView run, ExportFile file) {
    }

    // ---- Configuration ----------------------------------------------------------------------

    public IntegrationView create(SystemType type, String name, Environment environment,
                                  Map<String, String> configuration, Map<String, String> credentials,
                                  Integer syncFrequencyMinutes) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        ExternalSystemConnector connector = connectors.find(type).orElseThrow(() -> new BusinessRuleException(
                "connector-not-available", "No " + type + " connector is available yet. Vendor connectors are built "
                + "against confirmed vendor API documentation and permissions; use CSV_FILE or GENERIC_REST meanwhile."));
        ConnectorContext probe = new ConnectorContext(null, tenantId,
                configuration == null ? Map.of() : configuration, Map.of(), null);
        List<String> errors = connector.validateConfiguration(probe);
        if (!errors.isEmpty()) {
            throw new BadRequestException("invalid-integration-configuration", String.join("; ", errors));
        }
        if (syncFrequencyMinutes != null && !(connector instanceof PurchaseOrderSource)) {
            throw new BadRequestException("sync-not-supported", type + " integrations cannot be synchronised on a schedule.");
        }
        return tx.execute(status -> {
            if (integrations.existsByTenantIdAndIntegrationName(tenantId, name.trim())) {
                throw new ConflictException("integration-name-in-use", "An integration named " + name + " already exists.");
            }
            Integration integration = integrations.save(new Integration(tenantId, type, name.trim(), environment,
                    configuration, encryptor.encrypt(credentials), connector.capabilities(), syncFrequencyMinutes));
            audit.record(tenantId, "Integration", integration.getId(), "CREATED", null,
                    Payloads.of("systemType", type, "name", integration.getIntegrationName(),
                            "hasCredentials", integration.getEncryptedCredentials() != null));
            return IntegrationView.from(integration);
        });
    }

    public List<IntegrationView> list() {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        return integrations.findByTenantIdOrderByCreatedAtAsc(tenantId).stream().map(IntegrationView::from).toList();
    }

    public IntegrationView get(UUID id) {
        return IntegrationView.from(load(id, SecurityUtils.currentUser().tenantId()));
    }

    public IntegrationView setEnabled(UUID id, boolean enabled) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        return tx.execute(status -> {
            Integration integration = load(id, tenantId);
            if (enabled) {
                integration.enable();
            } else {
                integration.disable();
            }
            integration = integrations.save(integration);
            audit.record(tenantId, "Integration", id, enabled ? "ENABLED" : "DISABLED", null, null);
            return IntegrationView.from(integration);
        });
    }

    public PageResponse<RunView> logs(UUID id, int page, int size) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        load(id, tenantId);
        return PageResponse.from(runs.findByIntegrationIdAndTenantId(id, tenantId,
                PageRequests.of(page, size, Sort.by(Sort.Direction.DESC, "startedAt"))), RunView::from);
    }

    // ---- Execution --------------------------------------------------------------------------

    public RunView testConnection(UUID id) {
        Integration integration = load(id, SecurityUtils.currentUser().tenantId());
        ExternalSystemConnector connector = connectorFor(integration);
        IntegrationRun run = startRun(integration, RunOperation.TEST_CONNECTION, RunTrigger.MANUAL);
        ConnectionTestResult result;
        try {
            result = connector.testConnection(context(integration));
        } catch (RuntimeException e) {
            result = ConnectionTestResult.failed(safeMessage(e));
        }
        if (result.successful()) {
            run.finish(0, 0, 0, 0, result.message());
        } else {
            run.fail(result.message());
        }
        return finishRun(integration, run);
    }

    /** Pull-based synchronisation (manual trigger). */
    public RunView sync(UUID id) {
        return pull(load(id, SecurityUtils.currentUser().tenantId()), RunTrigger.MANUAL);
    }

    /** Scheduled synchronisation entry point (no user context). */
    public RunView syncScheduled(UUID integrationId) {
        Integration integration = integrations.findById(integrationId)
                .orElseThrow(() -> new NotFoundException("Integration", integrationId));
        return pull(integration, RunTrigger.SCHEDULED);
    }

    public List<UUID> findDueForScheduledSync(Instant now) {
        return integrations.findByStatusNotAndSyncFrequencyMinutesNotNull(IntegrationStatus.DISABLED).stream()
                .filter(integration -> integration.isDueForScheduledSync(now))
                .filter(integration -> connectors.find(integration.getSystemType(), PurchaseOrderSource.class).isPresent())
                .map(Integration::getId)
                .toList();
    }

    public RunView importFile(UUID id, MultipartFile file) {
        Integration integration = load(id, SecurityUtils.currentUser().tenantId());
        requireEnabled(integration);
        PurchaseOrderFileSource source = connectors.find(integration.getSystemType(), PurchaseOrderFileSource.class)
                .orElseThrow(() -> new BusinessRuleException("capability-not-supported",
                        integration.getSystemType() + " integrations do not accept file uploads."));
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("empty-file", "The uploaded file is empty.");
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("unreadable-file", "The uploaded file could not be read.");
        }
        IntegrationRun run = startRun(integration, RunOperation.IMPORT_PURCHASE_ORDERS, RunTrigger.FILE_UPLOAD);
        try {
            PurchaseOrderBatch batch = source.parsePurchaseOrders(context(integration), content);
            importBatch(integration, batch, run);
        } catch (RuntimeException e) {
            run.fail(safeMessage(e));
        }
        return finishRun(integration, run);
    }

    public ExportResult exportApprovedInvoices(UUID id) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        Integration integration = load(id, tenantId);
        requireEnabled(integration);
        InvoiceExportTarget target = connectors.find(integration.getSystemType(), InvoiceExportTarget.class)
                .orElseThrow(() -> new BusinessRuleException("capability-not-supported",
                        integration.getSystemType() + " integrations cannot export invoices."));
        IntegrationRun run = startRun(integration, RunOperation.EXPORT_INVOICES, RunTrigger.MANUAL);
        try {
            ExportFile file = tx.execute(status -> {
                List<InvoiceView> approved = invoices.findApprovedForExport(tenantId);
                ExportFile exported = target.exportInvoices(context(integration), approved);
                for (InvoiceView invoice : approved) {
                    invoices.changeStatus(invoice.id(), InvoiceStatus.EXPORTED);
                }
                run.finish(approved.size(), approved.size(), 0, 0,
                        "Exported " + approved.size() + " approved invoice(s) to " + exported.fileName());
                return exported;
            });
            return new ExportResult(finishRun(integration, run), file);
        } catch (RuntimeException e) {
            run.fail(safeMessage(e));
            finishRun(integration, run);
            throw e;
        }
    }

    // ---- Internals ---------------------------------------------------------------------------

    private RunView pull(Integration integration, RunTrigger trigger) {
        requireEnabled(integration);
        PurchaseOrderSource source = connectors.find(integration.getSystemType(), PurchaseOrderSource.class)
                .orElseThrow(() -> new BusinessRuleException("capability-not-supported",
                        integration.getSystemType() + " integrations do not support pull synchronisation; upload a file instead."));
        IntegrationRun run = startRun(integration, RunOperation.IMPORT_PURCHASE_ORDERS, trigger);
        try {
            importBatch(integration, source.fetchPurchaseOrders(context(integration)), run);
        } catch (RuntimeException e) {
            run.fail(safeMessage(e));
        }
        return finishRun(integration, run);
    }

    private void importBatch(Integration integration, PurchaseOrderBatch batch, IntegrationRun run) {
        int succeeded = 0;
        int skipped = 0;
        int failed = batch.errors().size();
        List<String> messages = new ArrayList<>(batch.errors());
        boolean autoSubmit = Boolean.parseBoolean(integration.getConfiguration().getOrDefault("autoSubmit", "false"));
        String sourceSystem = "INTEGRATION:" + integration.getId();

        for (CanonicalPurchaseOrder order : batch.orders()) {
            try {
                Boolean created = tx.execute(status -> importOne(integration, sourceSystem, order, autoSubmit));
                if (Boolean.TRUE.equals(created)) {
                    succeeded++;
                } else {
                    skipped++;
                }
            } catch (ApiException | DataIntegrityViolationException e) {
                failed++;
                messages.add(order.externalReference() + ": " + safeMessage(e));
            }
        }
        int processed = batch.orders().size() + batch.errors().size();
        String summary = "Imported " + succeeded + ", skipped " + skipped + " already imported, failed " + failed
                + (messages.isEmpty() ? "" : "\n" + String.join("\n", messages));
        run.finish(processed, succeeded, skipped, failed, summary);
    }

    private boolean importOne(Integration integration, String sourceSystem, CanonicalPurchaseOrder order,
                              boolean autoSubmit) {
        if (order.externalReference() == null || order.externalReference().isBlank()) {
            throw new BadRequestException("missing-external-reference", "Order has no external reference");
        }
        if (mappings.findByIntegrationIdAndEntityTypeAndExternalId(integration.getId(), PO_ENTITY,
                order.externalReference()).isPresent()) {
            return false;
        }
        UUID supplierTenantId = tenantDirectory.findActiveSupplierByCode(integration.getTenantId(), order.supplierCode())
                .orElseThrow(() -> new BusinessRuleException("unknown-supplier-code",
                        "No active supplier relationship with supplier code " + order.supplierCode()));
        PurchaseOrderCommand command = new PurchaseOrderCommand(supplierTenantId, order.externalReference(),
                order.orderNumber(), order.orderDate(), order.currencyCode(),
                order.lines() == null ? List.of() : order.lines().stream()
                        .map(line -> new PurchaseOrderCommand.Line(line.lineNumber(), line.itemCode(),
                                line.description(), line.quantity(), line.unitOfMeasure(), line.unitPrice(),
                                line.taxRate()))
                        .toList());
        ImportResult result = purchaseOrders.importOrder(integration.getTenantId(), sourceSystem, command, autoSubmit);
        mappings.save(new ExternalIdMapping(integration.getTenantId(), integration.getId(), PO_ENTITY,
                order.externalReference(), result.purchaseOrderId()));
        return result.created();
    }

    private IntegrationRun startRun(Integration integration, RunOperation operation, RunTrigger trigger) {
        return tx.execute(status -> runs.save(new IntegrationRun(integration.getTenantId(), integration.getId(),
                operation, trigger)));
    }

    private RunView finishRun(Integration integration, IntegrationRun run) {
        return tx.execute(status -> {
            IntegrationRun saved = runs.save(run);
            Integration current = integrations.findById(integration.getId()).orElseThrow();
            current.recordRun(saved.getStatus(), Instant.now());
            audit.record(current.getTenantId(), "Integration", current.getId(), "RUN_" + saved.getStatus(), null,
                    Payloads.of("runId", saved.getId(), "operation", saved.getOperation(),
                            "succeeded", saved.getRecordsSucceeded(), "failed", saved.getRecordsFailed()));
            if (saved.getStatus() == RunStatus.FAILED || saved.getStatus() == RunStatus.PARTIAL) {
                events.publish(EventTypes.INTEGRATION_FAILED, current.getTenantId(), "Integration", current.getId(),
                        Payloads.of("integrationName", current.getIntegrationName(),
                                "runId", saved.getId().toString(),
                                "status", saved.getStatus().name(),
                                "message", firstLine(saved.getMessage()),
                                EventTypes.RECIPIENTS, List.of(current.getTenantId().toString())));
                log.warn("Integration {} run {} finished {}", current.getId(), saved.getId(), saved.getStatus());
            }
            return RunView.from(saved);
        });
    }

    private ConnectorContext context(Integration integration) {
        return new ConnectorContext(integration.getId(), integration.getTenantId(), integration.getConfiguration(),
                encryptor.decrypt(integration.getEncryptedCredentials()), integration.getLastSuccessAt());
    }

    private ExternalSystemConnector connectorFor(Integration integration) {
        return connectors.find(integration.getSystemType()).orElseThrow(() -> new BusinessRuleException(
                "connector-not-available", "No connector is available for " + integration.getSystemType()));
    }

    private Integration load(UUID id, UUID tenantId) {
        return integrations.findByIdAndTenantId(id, tenantId).orElseThrow(() -> new NotFoundException("Integration", id));
    }

    private static void requireEnabled(Integration integration) {
        if (integration.getStatus() == IntegrationStatus.DISABLED) {
            throw new BusinessRuleException("integration-disabled", "The integration is disabled.");
        }
    }

    /** Messages shown in run logs: never include stack traces or credential material. */
    private static String safeMessage(Exception e) {
        String message = e.getMessage();
        if (e instanceof DataIntegrityViolationException) {
            return "Data conflict (for example a duplicate order number)";
        }
        if (message == null || message.isBlank()) {
            return e.getClass().getSimpleName();
        }
        return message.length() > 500 ? message.substring(0, 500) : message;
    }

    private static String firstLine(String message) {
        if (message == null) {
            return "";
        }
        int newline = message.indexOf('\n');
        return newline < 0 ? message : message.substring(0, newline);
    }
}
