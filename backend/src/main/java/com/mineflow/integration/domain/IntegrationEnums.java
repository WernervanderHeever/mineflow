package com.mineflow.integration.domain;

/**
 * Controlled values for the integration module.
 */
public final class IntegrationEnums {

    private IntegrationEnums() {
    }

    /** External system families. A connector must exist before an integration of that type can be created. */
    public enum SystemType {
        CSV_FILE,
        GENERIC_REST,
        SAGE,
        SAP
    }

    public enum Capability {
        TEST_CONNECTION,
        IMPORT_PURCHASE_ORDERS,
        EXPORT_INVOICES
    }

    public enum IntegrationStatus {
        ACTIVE,
        DISABLED,
        ERROR
    }

    public enum Environment {
        PRODUCTION,
        SANDBOX,
        TEST
    }

    public enum RunOperation {
        TEST_CONNECTION,
        IMPORT_PURCHASE_ORDERS,
        EXPORT_INVOICES
    }

    public enum RunTrigger {
        MANUAL,
        SCHEDULED,
        FILE_UPLOAD
    }

    public enum RunStatus {
        RUNNING,
        SUCCEEDED,
        PARTIAL,
        FAILED
    }
}
