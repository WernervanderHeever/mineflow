# ADR-0004: Supplier organisation relationship model

**Status:** Accepted

## Decision
A supplier is an **organisation** (tenant), not a row in a customer's supplier table. The specification's
`suppliers` table is therefore represented by:

- `tenants` with `organisation_type = SUPPLIER` (or `LOGISTICS_PROVIDER` / `MINING_CONTRACTOR`): the supplier's
  single, self-maintained MineFlow profile.
- `supplier_relationships (customer_tenant_id, supplier_tenant_id, supplier_code, status)`: one row per
  commercial relationship. `supplier_code` is the customer's own vendor code, used to resolve suppliers in ERP
  imports.

Lifecycle: the customer invites (`PENDING`), the supplier accepts (`ACTIVE`), and either side can suspend.
`GET /api/v1/suppliers` is a directory of active supplier organisations.

## Why
This is what produces the network effect in the business plan: one supplier integration serves every
participating customer, and supplier identity is never confused with organisation identity.

## Revisit when
Customers need per-relationship commercial data (payment terms, contracts, compliance documents). Add it to
the relationship, not the supplier profile.
