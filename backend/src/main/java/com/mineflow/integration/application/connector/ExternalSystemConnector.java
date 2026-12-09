package com.mineflow.integration.application.connector;

import java.util.List;
import java.util.Set;

import com.mineflow.integration.domain.IntegrationEnums.Capability;
import com.mineflow.integration.domain.IntegrationEnums.SystemType;

/**
 * Base connector contract. Capability-specific operations are expressed as separate typed interfaces
 * ({@link PurchaseOrderSource}, {@link PurchaseOrderFileSource}, {@link InvoiceExportTarget}) rather than
 * one generic interface, because vendors differ widely in what their APIs allow.
 */
public interface ExternalSystemConnector {

    SystemType systemType();

    Set<Capability> capabilities();

    /** Returns validation errors for the non-secret configuration (empty when valid). */
    List<String> validateConfiguration(ConnectorContext context);

    ConnectionTestResult testConnection(ConnectorContext context);
}
