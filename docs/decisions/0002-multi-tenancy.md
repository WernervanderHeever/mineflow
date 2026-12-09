# ADR-0002: Multi-tenant enforcement strategy

**Status:** Accepted

## Decision
Shared PostgreSQL database and schema with a `tenant_id` on every business table.

1. **Tenant context comes only from the validated access token** (`tid` claim) via `SecurityUtils`. No endpoint
   accepts a tenant identifier from the client as authority for access.
2. **Every repository query is tenant-scoped.** Records shared between two organisations (purchase orders,
   deliveries, goods receipts, invoices, reconciliations) carry both `tenant_id` (customer, the owner) and
   `supplier_tenant_id`, and visibility checks use both. Suppliers never see `DRAFT` purchase orders.
3. **Cross-tenant access requires an ACTIVE supplier relationship**, checked whenever an order is created,
   submitted or confirmed.
4. **Not found, not forbidden:** a record belonging to an unrelated organisation returns 404, so identifiers
   cannot be probed. The counter-party on a record gets 403 for actions it may not perform.
5. **Background work passes tenant IDs explicitly** (outbox events, integration runs, automatic
   reconciliation) and never relies on a thread-local user.
6. **Database safeguards:** foreign keys, check constraints, and triggers that make goods receipts and audit
   events immutable.

Covered by `TenantIsolationIT` (REST endpoints, lists, audit, user administration).

## Revisit when
A customer requires physical isolation, or tenant count and data volume justify PostgreSQL row-level security
(RLS) as a second enforcement layer. RLS fits this schema without changes to table design.
