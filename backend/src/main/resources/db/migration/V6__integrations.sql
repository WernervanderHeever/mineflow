-- MineFlow V6: external system integrations, run history and external identifier mapping.

CREATE TABLE integrations (
    id                     UUID PRIMARY KEY,
    tenant_id              UUID         NOT NULL REFERENCES tenants (id),
    system_type            VARCHAR(50)  NOT NULL
        CONSTRAINT ck_integrations_type CHECK (system_type IN ('CSV_FILE', 'GENERIC_REST', 'SAGE', 'SAP')),
    integration_name       VARCHAR(255) NOT NULL,
    environment            VARCHAR(30)  NOT NULL
        CONSTRAINT ck_integrations_environment CHECK (environment IN ('PRODUCTION', 'SANDBOX', 'TEST')),
    -- Non-secret settings only. Credentials live in encrypted_credentials (AES-256-GCM).
    configuration          JSONB        NOT NULL DEFAULT '{}'::jsonb,
    encrypted_credentials  TEXT,
    capabilities           VARCHAR(500) NOT NULL,
    sync_frequency_minutes INTEGER CONSTRAINT ck_integrations_frequency CHECK (sync_frequency_minutes IS NULL OR sync_frequency_minutes >= 5),
    status                 VARCHAR(30)  NOT NULL
        CONSTRAINT ck_integrations_status CHECK (status IN ('ACTIVE', 'DISABLED', 'ERROR')),
    last_run_at            TIMESTAMPTZ,
    last_run_status        VARCHAR(30),
    last_success_at        TIMESTAMPTZ,
    version                BIGINT       NOT NULL DEFAULT 0,
    created_at             TIMESTAMPTZ  NOT NULL,
    updated_at             TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_integrations_name UNIQUE (tenant_id, integration_name)
);

CREATE INDEX idx_integrations_tenant_status ON integrations (tenant_id, status);

CREATE TABLE integration_runs (
    id                UUID PRIMARY KEY,
    tenant_id         UUID        NOT NULL REFERENCES tenants (id),
    integration_id    UUID        NOT NULL REFERENCES integrations (id),
    operation         VARCHAR(50) NOT NULL,
    trigger_type      VARCHAR(30) NOT NULL CONSTRAINT ck_integration_runs_trigger CHECK (trigger_type IN ('MANUAL', 'SCHEDULED', 'FILE_UPLOAD')),
    status            VARCHAR(30) NOT NULL CONSTRAINT ck_integration_runs_status CHECK (status IN ('RUNNING', 'SUCCEEDED', 'PARTIAL', 'FAILED')),
    records_processed INTEGER     NOT NULL DEFAULT 0,
    records_succeeded INTEGER     NOT NULL DEFAULT 0,
    records_skipped   INTEGER     NOT NULL DEFAULT 0,
    records_failed    INTEGER     NOT NULL DEFAULT 0,
    message           TEXT,
    version           BIGINT      NOT NULL DEFAULT 0,
    started_at        TIMESTAMPTZ NOT NULL,
    finished_at       TIMESTAMPTZ
);

CREATE INDEX idx_integration_runs_integration ON integration_runs (integration_id, started_at DESC);

CREATE TABLE external_id_mappings (
    id             UUID PRIMARY KEY,
    tenant_id      UUID         NOT NULL REFERENCES tenants (id),
    integration_id UUID         NOT NULL REFERENCES integrations (id),
    entity_type    VARCHAR(100) NOT NULL,
    external_id    VARCHAR(255) NOT NULL,
    internal_id    UUID         NOT NULL,
    version        BIGINT       NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_external_id_mappings UNIQUE (integration_id, entity_type, external_id)
);

CREATE INDEX idx_external_id_mappings_internal ON external_id_mappings (tenant_id, entity_type, internal_id);
