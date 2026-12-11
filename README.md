# MineFlow

**Mining Supplier Integration Platform.** MineFlow is an API-first, multi-tenant integration layer that
connects mining operators, their suppliers, warehouses and finance systems. It automates the purchase order
lifecycle without replacing existing ERPs:

```
Purchase Order → Supplier Confirmation → Delivery → Goods Received → Invoice → Three-way Reconciliation → Export
```

Backend: Java 21, Spring Boot 3.5, PostgreSQL, RabbitMQ and Flyway, as a modular monolith (see
[architecture overview](docs/architecture/overview.md)). Web app: React 19, TypeScript and Vite (see
[frontend/README.md](frontend/README.md)).

---

## Status

This repository contains the MVP described in the engineering specification: the backend API and the web
application.

| Area | State |
|---|---|
| Organisations, users, roles, JWT auth with rotating refresh tokens | ✅ |
| Tenant isolation (token-derived tenant context, 404-on-foreign, relationship checks) | ✅ |
| Supplier directory and customer↔supplier relationships | ✅ |
| Purchase orders with an explicit state machine, idempotent creation, external-reference de-duplication | ✅ |
| Deliveries (partial deliveries, over-shipment guard, proof-of-delivery uploads) | ✅ |
| Goods received (immutable at database level, partial receipts, rejected quantities) | ✅ |
| Supplier invoices, automatic three-way matching, configurable tolerances, exception resolution | ✅ |
| Transactional outbox → RabbitMQ, idempotent consumers, dead-letter queues | ✅ |
| In-app and email notifications | ✅ |
| Immutable audit trail with correlation IDs | ✅ |
| Integration framework: CSV file connector (PO import, invoice export), generic REST pull connector | ✅ |
| Operational dashboards (buyer, warehouse, finance, supplier, platform) | ✅ |
| Web app: role-based screens for the whole workflow, administration and audit | ✅ |
| SAP / Sage connectors | ⏳ need vendor API access and documentation (see spec 7.9) |
| S3-compatible document storage, Redis-backed rate limiting | ⏳ [ADR-0007](docs/decisions/0007-document-storage.md), [ADR-0013](docs/decisions/0013-rate-limits-and-scaling.md) |
| Deployment pipeline, backups, POPIA review | ⏳ open ADRs [0010](docs/decisions/0010-data-retention-popia.md)–[0012](docs/decisions/0012-deployment-provider.md) |

## Quick start

Requirements: Java 21, Maven 3.9+, Docker.

```bash
# 1. Infrastructure: PostgreSQL, RabbitMQ, Mailpit
docker compose up -d postgres rabbitmq mailpit

# 2. Run the backend with the dev profile (dev-only secrets and a bootstrap admin are preconfigured)
cd backend
SPRING_PROFILES_ACTIVE=dev mvn spring-boot:run
```

- Web app: `cd frontend && npm install && npm run dev`, then http://localhost:5173
- API docs (Swagger UI): http://localhost:8080/swagger-ui.html
- Health: http://localhost:8080/actuator/health
- RabbitMQ UI: http://localhost:15672 (guest/guest). Mailpit UI: http://localhost:8025

To run everything in containers: `docker compose up -d --build`, then open http://localhost:3000. For anything
beyond local use, `cp .env.example .env` and set real secrets.

The dev profile creates the platform administrator `admin@mineflow.local` / `ChangeMe-Admin-2026!`.
**Never use the dev profile outside a developer machine.**

## Walkthrough (curl)

```bash
API=http://localhost:8080/api/v1

# Register a mining operator and a supplier (both start PENDING)
curl -s -X POST $API/tenants -H 'Content-Type: application/json' -d '{
  "name":"Rand Platinum Mine","organisationType":"MINING_OPERATOR",
  "admin":{"email":"buyer@example.com","password":"Buyer-Password-2026","firstName":"Thandi","lastName":"Nkosi"}}'
curl -s -X POST $API/tenants -H 'Content-Type: application/json' -d '{
  "name":"Highveld Bearings","organisationType":"SUPPLIER",
  "admin":{"email":"sales@example.com","password":"Supplier-Pass-2026","firstName":"Johan","lastName":"Botha"}}'

# Platform admin approves them
ADMIN=$(curl -s -X POST $API/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"admin@mineflow.local","password":"ChangeMe-Admin-2026!"}' | jq -r .accessToken)
curl -s -H "Authorization: Bearer $ADMIN" "$API/platform/tenants?status=PENDING"
curl -s -X POST -H "Authorization: Bearer $ADMIN" $API/platform/tenants/<tenantId>/activate
```

Then, with each organisation's token:

1. Operator: `POST /supplier-relationships` → supplier: `POST /supplier-relationships/{id}/accept`
2. Operator: `POST /purchase-orders` (send an `Idempotency-Key` header) → `POST /purchase-orders/{id}/submit`
3. Supplier: `POST /purchase-orders/{id}/confirm` → `POST /deliveries` → `POST /deliveries/{id}/dispatch`
4. Warehouse: `POST /goods-received`
5. Supplier: `POST /invoices`. Three-way matching runs automatically.
6. Finance: `GET /invoices/{id}/reconciliation`, `GET /reconciliation/exceptions`,
   `POST /reconciliation/{id}/resolve`
7. Finance export: `POST /integrations/{id}/export-invoices` (CSV integration)

`ProcurementWorkflowIT` runs exactly this flow end to end and is the best executable reference.

## Project structure

```
backend/src/main/java/com/mineflow/
  common/          config, security context, RFC 9457 errors, correlation IDs, idempotency, rate limiting, outbox
  identity/        users, memberships, login/refresh/logout, registration, platform bootstrap
  tenant/          organisations, supplier directory, supplier relationships
  procurement/     purchase orders and their state machine
  delivery/        deliveries, proof-of-delivery documents
  inventory/       goods-received records
  invoicing/       supplier invoices
  reconciliation/  three-way matcher, tolerances, exception resolution
  integration/     connector contract, registry, CSV and REST connectors, credential encryption, run history
  notification/    RabbitMQ consumer, in-app notifications, email
  audit/           append-only audit trail
  document/        document storage abstraction
  reporting/       dashboard read model
backend/src/main/resources/db/migration/   Flyway migrations
docs/decisions/                            Architecture Decision Records (spec section 21)
```

Each module has `api` (controllers, DTOs), `application` (use cases, public facades), `domain` (entities,
state machines, rules) and `infrastructure` (repositories, adapters). Modules talk to each other only through
`application` facades (for example `PurchaseOrderFacade`), never through another module's repositories.

## Testing

```bash
cd backend
mvn test     # unit tests: state machines, money arithmetic, three-way matcher, CSV codec, encryption
mvn verify   # + integration tests against real PostgreSQL and RabbitMQ via Testcontainers (needs Docker)
```

| Suite | Covers |
|---|---|
| `ProcurementWorkflowIT` | The full spec 17.4 workflow across two organisations: permissions, over-shipment, partial receipt, discrepancy detection and resolution, async notifications, invoice export, idempotent CSV import, audit history |
| `TenantIsolationIT` | Cross-tenant reads and writes, 401/403 handling, pending organisations, refresh-token rotation and reuse detection |
| `IdempotencyIT` | Idempotency-Key replay, payload mismatch, business-key de-duplication |

The web app has Vitest unit tests (`npm test`) and a Playwright browser test (`frontend/e2e`) that performs the
whole workflow through the UI as a platform admin, an operator and a supplier.

CI (GitHub Actions) runs the backend tests, the frontend type-check, tests and build, builds both container
images (Trivy scan), then starts the full stack with Docker Compose and runs the browser test against it.
CodeQL runs static analysis.

## Configuration

| Variable | Purpose |
|---|---|
| `MINEFLOW_DB_URL`, `MINEFLOW_DB_USERNAME`, `MINEFLOW_DB_PASSWORD` | PostgreSQL connection |
| `MINEFLOW_RABBITMQ_HOST` (+ `_PORT`, `_USERNAME`, `_PASSWORD`) | RabbitMQ connection |
| `MINEFLOW_JWT_SECRET` | HS256 signing secret, at least 32 bytes. Required. |
| `MINEFLOW_CREDENTIAL_KEY` | 32-byte base64 AES key for integration credentials |
| `MINEFLOW_BOOTSTRAP_ADMIN_EMAIL` / `_PASSWORD` | First platform administrator |
| `MINEFLOW_EMAIL_MODE` | `log` (default) or `smtp` (`MINEFLOW_SMTP_HOST`, `MINEFLOW_SMTP_PORT`) |
| `MINEFLOW_CORS_ORIGINS` | Allowed web origins |
| `MINEFLOW_RATE_LIMIT_PER_MINUTE` | Per-organisation request limit (default 600) |
| `MINEFLOW_DOCUMENT_STORAGE_PATH` | Document storage directory |

## Safety boundary

MineFlow never sends commands to mining machinery, PLCs, SCADA, ventilation or other safety-critical systems,
and never initiates payments. Approved invoices are exported to the customer's own finance system.
