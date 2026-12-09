-- MineFlow V5: audit trail, transactional outbox, idempotency, consumer deduplication, documents, notifications.

CREATE TABLE audit_events (
    id              UUID PRIMARY KEY,
    tenant_id       UUID,
    actor_tenant_id UUID,
    actor_user_id   UUID,
    entity_type     VARCHAR(100) NOT NULL,
    entity_id       UUID,
    action          VARCHAR(100) NOT NULL,
    old_values      JSONB,
    new_values      JSONB,
    correlation_id  VARCHAR(100),
    created_at      TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_audit_events_entity ON audit_events (tenant_id, entity_type, entity_id);
CREATE INDEX idx_audit_events_tenant_created ON audit_events (tenant_id, created_at DESC);
CREATE INDEX idx_audit_events_actor_tenant ON audit_events (actor_tenant_id, created_at DESC);

CREATE TRIGGER trg_audit_events_immutable
    BEFORE UPDATE OR DELETE ON audit_events
    FOR EACH ROW EXECUTE FUNCTION mineflow_prevent_modification();

CREATE TABLE outbox_events (
    id              UUID PRIMARY KEY,
    tenant_id       UUID,
    aggregate_type  VARCHAR(100) NOT NULL,
    aggregate_id    UUID,
    event_type      VARCHAR(150) NOT NULL,
    event_version   INTEGER      NOT NULL,
    payload         JSONB        NOT NULL,
    status          VARCHAR(30)  NOT NULL CONSTRAINT ck_outbox_status CHECK (status IN ('PENDING', 'PUBLISHED', 'FAILED')),
    attempts        INTEGER      NOT NULL DEFAULT 0,
    last_error      VARCHAR(1000),
    next_attempt_at TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL,
    published_at    TIMESTAMPTZ
);

CREATE INDEX idx_outbox_events_pending ON outbox_events (created_at) WHERE status = 'PENDING';
CREATE INDEX idx_outbox_events_failed ON outbox_events (created_at) WHERE status = 'FAILED';

CREATE TABLE idempotency_records (
    id                    UUID PRIMARY KEY,
    tenant_id             UUID         NOT NULL,
    idempotency_key       VARCHAR(255) NOT NULL,
    request_hash          VARCHAR(128) NOT NULL,
    status                VARCHAR(30)  NOT NULL CONSTRAINT ck_idempotency_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    response_status       INTEGER,
    response_body         TEXT,
    response_content_type VARCHAR(255),
    created_at            TIMESTAMPTZ  NOT NULL,
    expires_at            TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_idempotency_records UNIQUE (tenant_id, idempotency_key)
);

CREATE INDEX idx_idempotency_records_expiry ON idempotency_records (expires_at);

CREATE TABLE processed_messages (
    consumer     VARCHAR(100) NOT NULL,
    event_id     UUID         NOT NULL,
    processed_at TIMESTAMPTZ  NOT NULL,
    PRIMARY KEY (consumer, event_id)
);

CREATE TABLE documents (
    id                    UUID PRIMARY KEY,
    owner_tenant_id       UUID         NOT NULL REFERENCES tenants (id),
    uploaded_by_tenant_id UUID         NOT NULL REFERENCES tenants (id),
    uploaded_by_user_id   UUID         NOT NULL REFERENCES users (id),
    entity_type           VARCHAR(100) NOT NULL,
    entity_id             UUID         NOT NULL,
    document_type         VARCHAR(50)  NOT NULL,
    file_name             VARCHAR(255) NOT NULL,
    content_type          VARCHAR(100) NOT NULL,
    size_bytes            BIGINT       NOT NULL,
    sha256                VARCHAR(64)  NOT NULL,
    storage_key           VARCHAR(500) NOT NULL,
    version               BIGINT       NOT NULL DEFAULT 0,
    created_at            TIMESTAMPTZ  NOT NULL
);

CREATE INDEX idx_documents_entity ON documents (owner_tenant_id, entity_type, entity_id);

CREATE TABLE notifications (
    id          UUID PRIMARY KEY,
    tenant_id   UUID          NOT NULL REFERENCES tenants (id),
    event_id    UUID          NOT NULL,
    event_type  VARCHAR(150)  NOT NULL,
    title       VARCHAR(255)  NOT NULL,
    message     VARCHAR(1000) NOT NULL,
    entity_type VARCHAR(100),
    entity_id   UUID,
    read_at     TIMESTAMPTZ,
    version     BIGINT        NOT NULL DEFAULT 0,
    created_at  TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_notifications_event UNIQUE (tenant_id, event_id)
);

CREATE INDEX idx_notifications_tenant_created ON notifications (tenant_id, created_at DESC);
