# ADR-0005: External identifier and idempotency design

**Status:** Accepted

## Decision
There are two independent layers of protection against duplicates.

1. **Business keys (always on).**
   - `purchase_orders (tenant_id, source_system, external_reference)` is unique. `source_system` is `API` for
     direct calls and `INTEGRATION:<integration id>` for connector imports, so an external order cannot be
     imported twice for the same customer and originating system.
   - `purchase_orders (tenant_id, order_number)`, `invoices (tenant_id, supplier_tenant_id, invoice_number)`,
     `goods_received (tenant_id, receipt_reference)` are unique.
   - `external_id_mappings (integration_id, entity_type, external_id)` records which external record produced
     which MineFlow record; re-imports are counted as *skipped*, not failed.
2. **Request idempotency (`Idempotency-Key` header) on any authenticated POST.**
   - The key is claimed atomically per tenant (`INSERT … ON CONFLICT DO NOTHING`) before the request runs.
   - Same key + same payload → the original status and body are replayed (`Idempotent-Replayed: true`).
   - Same key + different payload → 422. Same key while the first request is still running → 409.
   - 5xx responses release the key so the client can retry. Keys expire after 24 hours.
   - Multipart uploads are excluded; file imports rely on the business-key layer.

Covered by `IdempotencyIT` and the re-import assertions in `ProcurementWorkflowIT`.
