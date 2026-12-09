-- MineFlow V2: purchase orders. tenant_id is the issuing (customer) organisation.

CREATE TABLE purchase_orders (
    id                      UUID PRIMARY KEY,
    tenant_id               UUID          NOT NULL REFERENCES tenants (id),
    supplier_tenant_id      UUID          NOT NULL REFERENCES tenants (id),
    source_system           VARCHAR(100)  NOT NULL,
    external_reference      VARCHAR(150),
    order_number            VARCHAR(100)  NOT NULL,
    order_date              DATE          NOT NULL,
    currency_code           VARCHAR(3)    NOT NULL,
    subtotal                NUMERIC(19, 4) NOT NULL,
    tax_amount              NUMERIC(19, 4) NOT NULL,
    total_amount            NUMERIC(19, 4) NOT NULL,
    status                  VARCHAR(40)   NOT NULL
        CONSTRAINT ck_purchase_orders_status CHECK (status IN (
            'DRAFT', 'SUBMITTED', 'ACKNOWLEDGED', 'PARTIALLY_CONFIRMED', 'REJECTED',
            'PARTIALLY_RECEIVED', 'FULLY_RECEIVED', 'CLOSED', 'CANCELLED')),
    supplier_reference      VARCHAR(100),
    estimated_delivery_date DATE,
    supplier_comments       VARCHAR(1000),
    status_reason           VARCHAR(1000),
    created_by              UUID,
    version                 BIGINT        NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ   NOT NULL,
    updated_at              TIMESTAMPTZ   NOT NULL,
    CONSTRAINT ck_purchase_orders_amounts CHECK (subtotal >= 0 AND tax_amount >= 0 AND total_amount >= 0),
    CONSTRAINT ck_purchase_orders_currency CHECK (currency_code ~ '^[A-Z]{3}$')
);

CREATE UNIQUE INDEX uq_purchase_orders_order_number ON purchase_orders (tenant_id, order_number);
-- An external purchase order may only be imported once per customer and originating system/integration.
CREATE UNIQUE INDEX uq_purchase_orders_external_reference
    ON purchase_orders (tenant_id, source_system, external_reference) WHERE external_reference IS NOT NULL;
CREATE INDEX idx_purchase_orders_tenant_status ON purchase_orders (tenant_id, status);
CREATE INDEX idx_purchase_orders_supplier_created ON purchase_orders (supplier_tenant_id, created_at);
CREATE INDEX idx_purchase_orders_supplier_status ON purchase_orders (supplier_tenant_id, status);

CREATE TABLE purchase_order_items (
    id                UUID PRIMARY KEY,
    purchase_order_id UUID           NOT NULL REFERENCES purchase_orders (id) ON DELETE CASCADE,
    line_number       INTEGER        NOT NULL CONSTRAINT ck_po_items_line CHECK (line_number > 0),
    item_code         VARCHAR(100)   NOT NULL,
    description       VARCHAR(500)   NOT NULL,
    quantity          NUMERIC(19, 4) NOT NULL CONSTRAINT ck_po_items_quantity CHECK (quantity > 0),
    unit_of_measure   VARCHAR(30)    NOT NULL,
    unit_price        NUMERIC(19, 4) NOT NULL CONSTRAINT ck_po_items_price CHECK (unit_price >= 0),
    tax_rate          NUMERIC(9, 4)  NOT NULL CONSTRAINT ck_po_items_tax_rate CHECK (tax_rate >= 0 AND tax_rate <= 100),
    line_total        NUMERIC(19, 4) NOT NULL,
    tax_amount        NUMERIC(19, 4) NOT NULL,
    quantity_received NUMERIC(19, 4) NOT NULL DEFAULT 0 CONSTRAINT ck_po_items_received CHECK (quantity_received >= 0),
    quantity_rejected NUMERIC(19, 4) NOT NULL DEFAULT 0 CONSTRAINT ck_po_items_rejected CHECK (quantity_rejected >= 0),
    created_at        TIMESTAMPTZ    NOT NULL,
    updated_at        TIMESTAMPTZ    NOT NULL,
    CONSTRAINT uq_po_items_line UNIQUE (purchase_order_id, line_number),
    CONSTRAINT ck_po_items_not_over_received CHECK (quantity_received <= quantity)
);
