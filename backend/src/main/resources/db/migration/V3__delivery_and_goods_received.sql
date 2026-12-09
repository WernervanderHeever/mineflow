-- MineFlow V3: deliveries and goods-received records.
-- tenant_id is the receiving (customer) organisation that owns the purchase order.

CREATE TABLE deliveries (
    id                   UUID PRIMARY KEY,
    tenant_id            UUID          NOT NULL REFERENCES tenants (id),
    purchase_order_id    UUID          NOT NULL REFERENCES purchase_orders (id),
    supplier_tenant_id   UUID          NOT NULL REFERENCES tenants (id),
    delivery_reference   VARCHAR(100)  NOT NULL,
    expected_date        TIMESTAMPTZ,
    dispatched_at        TIMESTAMPTZ,
    actual_delivery_date TIMESTAMPTZ,
    status               VARCHAR(40)   NOT NULL
        CONSTRAINT ck_deliveries_status CHECK (status IN (
            'PLANNED', 'DISPATCHED', 'IN_TRANSIT', 'DELIVERED', 'PARTIALLY_DELIVERED', 'FAILED', 'CANCELLED')),
    carrier              VARCHAR(255),
    notes                VARCHAR(1000),
    version              BIGINT        NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ   NOT NULL,
    updated_at           TIMESTAMPTZ   NOT NULL,
    CONSTRAINT uq_deliveries_reference UNIQUE (supplier_tenant_id, delivery_reference)
);

CREATE INDEX idx_deliveries_tenant_status ON deliveries (tenant_id, status);
CREATE INDEX idx_deliveries_supplier_status ON deliveries (supplier_tenant_id, status);
CREATE INDEX idx_deliveries_purchase_order ON deliveries (purchase_order_id);

CREATE TABLE delivery_items (
    id                     UUID PRIMARY KEY,
    delivery_id            UUID           NOT NULL REFERENCES deliveries (id) ON DELETE CASCADE,
    purchase_order_item_id UUID           NOT NULL REFERENCES purchase_order_items (id),
    quantity               NUMERIC(19, 4) NOT NULL CONSTRAINT ck_delivery_items_quantity CHECK (quantity > 0),
    CONSTRAINT uq_delivery_items UNIQUE (delivery_id, purchase_order_item_id)
);

CREATE TABLE goods_received (
    id                 UUID PRIMARY KEY,
    tenant_id          UUID         NOT NULL REFERENCES tenants (id),
    purchase_order_id  UUID         NOT NULL REFERENCES purchase_orders (id),
    delivery_id        UUID         REFERENCES deliveries (id),
    supplier_tenant_id UUID         NOT NULL REFERENCES tenants (id),
    receipt_reference  VARCHAR(100) NOT NULL,
    received_by        UUID         NOT NULL REFERENCES users (id),
    received_at        TIMESTAMPTZ  NOT NULL,
    status             VARCHAR(30)  NOT NULL CONSTRAINT ck_goods_received_status CHECK (status IN ('CONFIRMED')),
    notes              VARCHAR(1000),
    version            BIGINT       NOT NULL DEFAULT 0,
    created_at         TIMESTAMPTZ  NOT NULL,
    CONSTRAINT uq_goods_received_reference UNIQUE (tenant_id, receipt_reference)
);

CREATE INDEX idx_goods_received_purchase_order ON goods_received (purchase_order_id);
CREATE INDEX idx_goods_received_delivery ON goods_received (delivery_id);

CREATE TABLE goods_received_items (
    id                     UUID PRIMARY KEY,
    goods_received_id      UUID           NOT NULL REFERENCES goods_received (id),
    purchase_order_item_id UUID           NOT NULL REFERENCES purchase_order_items (id),
    quantity_expected      NUMERIC(19, 4) NOT NULL,
    quantity_received      NUMERIC(19, 4) NOT NULL CONSTRAINT ck_gr_items_received CHECK (quantity_received >= 0),
    quantity_rejected      NUMERIC(19, 4) NOT NULL CONSTRAINT ck_gr_items_rejected CHECK (quantity_rejected >= 0),
    rejection_reason       VARCHAR(500),
    CONSTRAINT ck_gr_items_positive CHECK (quantity_received + quantity_rejected > 0),
    CONSTRAINT ck_gr_items_reason CHECK (quantity_rejected = 0 OR rejection_reason IS NOT NULL)
);

CREATE INDEX idx_goods_received_items_po_item ON goods_received_items (purchase_order_item_id);

-- Confirmed receipts must never be silently overwritten or deleted. Corrections are recorded as new,
-- auditable receipt records. This is enforced at database level as a safeguard behind the application.
CREATE FUNCTION mineflow_prevent_modification() RETURNS trigger AS
$$
BEGIN
    RAISE EXCEPTION 'Records in % are immutable', TG_TABLE_NAME USING ERRCODE = 'integrity_constraint_violation';
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_goods_received_immutable
    BEFORE UPDATE OR DELETE ON goods_received
    FOR EACH ROW EXECUTE FUNCTION mineflow_prevent_modification();

CREATE TRIGGER trg_goods_received_items_immutable
    BEFORE UPDATE OR DELETE ON goods_received_items
    FOR EACH ROW EXECUTE FUNCTION mineflow_prevent_modification();
