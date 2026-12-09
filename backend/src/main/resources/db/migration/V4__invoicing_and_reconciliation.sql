-- MineFlow V4: supplier invoices and three-way reconciliation.

CREATE TABLE invoices (
    id                 UUID PRIMARY KEY,
    tenant_id          UUID           NOT NULL REFERENCES tenants (id),
    supplier_tenant_id UUID           NOT NULL REFERENCES tenants (id),
    purchase_order_id  UUID           NOT NULL REFERENCES purchase_orders (id),
    invoice_number     VARCHAR(100)   NOT NULL,
    invoice_date       DATE           NOT NULL,
    currency_code      VARCHAR(3)     NOT NULL CONSTRAINT ck_invoices_currency CHECK (currency_code ~ '^[A-Z]{3}$'),
    subtotal           NUMERIC(19, 4) NOT NULL,
    tax_amount         NUMERIC(19, 4) NOT NULL,
    total_amount       NUMERIC(19, 4) NOT NULL,
    status             VARCHAR(40)    NOT NULL
        CONSTRAINT ck_invoices_status CHECK (status IN (
            'RECEIVED', 'VALIDATING', 'MATCHED', 'DISCREPANCY', 'APPROVED', 'REJECTED', 'EXPORTED')),
    exported_at        TIMESTAMPTZ,
    version            BIGINT         NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ    NOT NULL,
    updated_at         TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_invoices_number UNIQUE (tenant_id, supplier_tenant_id, invoice_number),
    CONSTRAINT ck_invoices_amounts CHECK (subtotal >= 0 AND tax_amount >= 0 AND total_amount >= 0)
);

CREATE INDEX idx_invoices_tenant_number ON invoices (tenant_id, invoice_number);
CREATE INDEX idx_invoices_tenant_status ON invoices (tenant_id, status);
CREATE INDEX idx_invoices_supplier_status ON invoices (supplier_tenant_id, status);
CREATE INDEX idx_invoices_purchase_order ON invoices (purchase_order_id);

CREATE TABLE invoice_items (
    id                     UUID PRIMARY KEY,
    invoice_id             UUID           NOT NULL REFERENCES invoices (id) ON DELETE CASCADE,
    line_number            INTEGER        NOT NULL CONSTRAINT ck_invoice_items_line CHECK (line_number > 0),
    purchase_order_item_id UUID           REFERENCES purchase_order_items (id),
    item_code              VARCHAR(100)   NOT NULL,
    description            VARCHAR(500),
    quantity               NUMERIC(19, 4) NOT NULL CONSTRAINT ck_invoice_items_quantity CHECK (quantity > 0),
    unit_price             NUMERIC(19, 4) NOT NULL CONSTRAINT ck_invoice_items_price CHECK (unit_price >= 0),
    tax_rate               NUMERIC(9, 4)  NOT NULL CONSTRAINT ck_invoice_items_tax CHECK (tax_rate >= 0 AND tax_rate <= 100),
    line_total             NUMERIC(19, 4) NOT NULL,
    tax_amount             NUMERIC(19, 4) NOT NULL,
    CONSTRAINT uq_invoice_items_line UNIQUE (invoice_id, line_number)
);

CREATE TABLE reconciliations (
    id                 UUID PRIMARY KEY,
    tenant_id          UUID          NOT NULL REFERENCES tenants (id),
    invoice_id         UUID          NOT NULL REFERENCES invoices (id),
    purchase_order_id  UUID          NOT NULL REFERENCES purchase_orders (id),
    supplier_tenant_id UUID          NOT NULL REFERENCES tenants (id),
    status             VARCHAR(30)   NOT NULL
        CONSTRAINT ck_reconciliations_status CHECK (status IN (
            'MATCHED', 'EXCEPTIONS', 'RESOLVED_APPROVED', 'RESOLVED_REJECTED', 'SUPERSEDED')),
    performed_by       UUID,
    performed_at       TIMESTAMPTZ   NOT NULL,
    resolved_by        UUID,
    resolved_at        TIMESTAMPTZ,
    resolution_comment VARCHAR(1000),
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ   NOT NULL,
    updated_at         TIMESTAMPTZ   NOT NULL
);

CREATE INDEX idx_reconciliations_tenant_status ON reconciliations (tenant_id, status);
CREATE INDEX idx_reconciliations_invoice ON reconciliations (invoice_id);

CREATE TABLE reconciliation_discrepancies (
    id                UUID PRIMARY KEY,
    reconciliation_id UUID          NOT NULL REFERENCES reconciliations (id) ON DELETE CASCADE,
    tenant_id         UUID          NOT NULL REFERENCES tenants (id),
    type              VARCHAR(50)   NOT NULL
        CONSTRAINT ck_discrepancies_type CHECK (type IN (
            'QUANTITY_MISMATCH', 'PRICE_MISMATCH', 'SUPPLIER_MISMATCH', 'DUPLICATE_INVOICE',
            'MISSING_PURCHASE_ORDER', 'MISSING_GOODS_RECEIVED', 'CURRENCY_MISMATCH', 'TAX_MISMATCH',
            'TOTAL_MISMATCH', 'ITEM_MISMATCH')),
    line_reference    VARCHAR(100),
    expected_value    VARCHAR(255),
    actual_value      VARCHAR(255),
    message           VARCHAR(1000) NOT NULL,
    status            VARCHAR(30)   NOT NULL
        CONSTRAINT ck_discrepancies_status CHECK (status IN ('OPEN', 'ACCEPTED', 'REJECTED', 'SUPERSEDED')),
    created_at        TIMESTAMPTZ   NOT NULL
);

CREATE INDEX idx_discrepancies_tenant_status ON reconciliation_discrepancies (tenant_id, status);
CREATE INDEX idx_discrepancies_reconciliation ON reconciliation_discrepancies (reconciliation_id);

-- Per-organisation matching tolerances. Defaults are strict (zero tolerance, no automatic approval).
CREATE TABLE reconciliation_settings (
    tenant_id                  UUID PRIMARY KEY REFERENCES tenants (id),
    price_tolerance_percent    NUMERIC(9, 4)  NOT NULL DEFAULT 0 CONSTRAINT ck_settings_price CHECK (price_tolerance_percent >= 0),
    quantity_tolerance_percent NUMERIC(9, 4)  NOT NULL DEFAULT 0 CONSTRAINT ck_settings_qty CHECK (quantity_tolerance_percent >= 0),
    amount_tolerance           NUMERIC(19, 4) NOT NULL DEFAULT 0 CONSTRAINT ck_settings_amount CHECK (amount_tolerance >= 0),
    auto_approve_matched       BOOLEAN        NOT NULL DEFAULT FALSE,
    version                    BIGINT         NOT NULL DEFAULT 0,
    updated_at                 TIMESTAMPTZ    NOT NULL
);
