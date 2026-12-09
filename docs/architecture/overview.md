# Architecture overview

MineFlow is a **modular monolith**: one deployable Spring Boot application with strict module boundaries, one
PostgreSQL database, and RabbitMQ for asynchronous work. This keeps the team small and deployments simple, and
any module can be extracted into a service later if scale or ownership justify it (spec 4.1, 24).

```text
                     External systems (ERP, supplier ERP, logistics)
                                     │  REST / CSV files
                                     ▼
 ┌───────────────────────────────── Spring Boot ─────────────────────────────────┐
 │  Filters: correlation ID → Spring Security (JWT) → rate limit → idempotency   │
 │                                                                               │
 │  identity ─ tenant ─ procurement ─ delivery ─ inventory ─ invoicing ─ reconciliation
 │      │          │         ▲   facade      ▲ facade      ▲  facade        │     │
 │      │          │         └───────────────┴─────────────┴────────────────┘     │
 │      │          │                                                              │
 │  integration (connector registry → CSV / REST connectors → canonical model)    │
 │                                                                               │
 │  audit (append-only)      outbox_events ── OutboxRelay ──► RabbitMQ           │
 └─────────────────────────────────────┬─────────────────────────────┬───────────┘
                                       ▼                             ▼
                                  PostgreSQL                 mineflow.events (topic)
                              (Flyway, tenant_id)                  │
                                                                   ▼
                                                notification consumer (+ DLQ) → in-app / email
```

## Request path
1. `CorrelationIdFilter` assigns or accepts `X-Correlation-Id` and puts it in the logging context.
2. Spring Security validates the bearer JWT. The tenant, organisation type and roles come only from the token.
3. `RateLimitFilter` applies a per-organisation limit. `IdempotencyFilter` handles `Idempotency-Key`.
4. The controller checks the role (`@PreAuthorize`). The application service checks the business rules,
   ownership and organisation relationship, changes the aggregate through its state machine, then writes the
   audit event and the outbox event in the same transaction.

## Module dependencies (allowed direction)
```
reporting ─┐ (read-only SQL)
integration ──► procurement, invoicing, tenant
reconciliation ──► invoicing, procurement
invoicing ──► procurement
inventory ──► procurement, delivery
delivery ──► procurement, document
procurement ──► tenant
identity ──► tenant
notification ──► identity
all ──► common, audit
```

## Purchase order state machine
```
DRAFT ──submit──► SUBMITTED ──confirm──► ACKNOWLEDGED ──receipt──► PARTIALLY_RECEIVED ──► FULLY_RECEIVED ──► CLOSED
  │                  │  └──reject──► REJECTED                         └──────── close ─────────────┘
  └──cancel──────────┴──────────────── cancel (before any receipt) ──► CANCELLED
```

## Invoice and reconciliation
```
RECEIVED ──(auto, after commit)──► VALIDATING ──► MATCHED ─────┬─► APPROVED ──export──► EXPORTED
                                               └► DISCREPANCY ─┴─► REJECTED
```
The three-way matcher compares order, receipts and invoice: supplier, currency, item, unit price (tolerance),
tax rate, quantity against received-but-not-yet-invoiced (tolerance), arithmetic of stated totals (tolerance),
missing receipts, and likely duplicates.
