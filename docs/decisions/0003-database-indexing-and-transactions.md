# ADR-0003: Database indexing and transaction strategy

**Status:** Accepted

## Decision
- **Schema ownership:** Flyway migrations (`db/migration`) are the only way the schema changes; Hibernate runs
  with `ddl-auto: validate`.
- **Identifiers and time:** application-generated UUIDs; all timestamps `TIMESTAMPTZ` in UTC.
- **Indexes:** every list query is tenant-leading, e.g. `(tenant_id, status)`, `(supplier_tenant_id, status)`,
  `(tenant_id, order_number)` unique, `(tenant_id, invoice_number)`, `(tenant_id, entity_type, entity_id)` on
  audit events. Partial indexes for the outbox (`WHERE status = 'PENDING'`) and external references.
- **Constraints:** enum-like columns have CHECK constraints; quantities and amounts are non-negative; a line
  cannot be over-received (`quantity_received <= quantity`).
- **Transactions:** one transaction per use case in the application layer. The business change, its audit event
  and its outbox event commit atomically. Aggregates use optimistic locking (`@Version`); a conflicting
  concurrent update returns HTTP 409.
- **Integration imports** use one transaction per imported record so one bad record does not roll back a batch.
- **Eventual consistency boundaries:** notifications, automatic reconciliation and integration runs happen
  after commit and may lag by seconds.

## Revisit when
Reporting queries start to compete with transactional load (introduce a read replica or a reporting store).
