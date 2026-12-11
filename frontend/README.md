# MineFlow web application

React 19 + TypeScript + Vite single-page app for operators, suppliers, warehouse, finance and platform
administrators (engineering specification section 16). It talks only to the documented REST API; the backend
remains the authority for every permission and business rule.

## Run it

```bash
# Backend running on :8080 (see the root README), then:
npm install
npm run dev          # http://localhost:5173, proxies /api to :8080
```

Or run the whole stack in containers from the repository root: `docker compose up -d --build`, then open
http://localhost:3000.

| Command | Purpose |
|---|---|
| `npm run typecheck` | TypeScript check |
| `npm test` | Unit tests (Vitest + Testing Library) |
| `npm run build` | Type-check and production build to `dist/` |
| `npm run e2e` | Browser tests (Playwright) against a running stack, default http://localhost:3000 |

## What is where

```
src/
  api/          fetch client (tokens, refresh, RFC 9457 errors, idempotency keys) and API types
  auth/         sign-in state and role/organisation permission helpers
  components/   layout, shared UI, and the order lifecycle track
  pages/        one file per screen
  lib/          formatting (en-ZA money and dates) and organisation-name lookup
e2e/            Playwright test of the full purchase-order-to-approved-invoice workflow
```

## Screens

| Area | Who | What they do |
|---|---|---|
| Overview | everyone | "Needs your action" queue, recent orders with progress, role-specific figures |
| Purchase orders | buyers, suppliers | List and filter; create with live totals; send, cancel, close; supplier accepts or rejects |
| Deliveries | suppliers, warehouse | Schedule partial or full shipments, dispatch, confirm arrival, upload proof of delivery |
| Goods received | warehouse | Count accepted and rejected quantities against an order or delivery |
| Invoices | suppliers, finance | Submit with pre-filled billable quantities; see automatic matching; approve or reject |
| Invoice discrepancies | finance | All open matching exceptions |
| Suppliers / Customers | admins | Invite suppliers with a vendor code; suppliers accept invitations |
| Integrations | admins | CSV import, approved-invoice export, REST pull, run history |
| People, Matching rules, Audit history | admins, finance, auditors | Users and roles, tolerances, permanent change history |
| Organisations | platform admins | Approve or suspend registrations |

## Design notes

- **Tokens:** magnetite ink `#1D2733`, rock dust `#EEF1F3`, oxidised copper `#23726C` for primary actions and
  completed steps, hi-vis amber `#E8A317` used only for "waiting on you", signal red `#B4372F` for problems.
- **Type:** Archivo variable (self-hosted) with condensed widths for headings and tabular figures for amounts.
- **Lifecycle track:** every order shows Ordered → Confirmed → Shipped → Received → Invoiced → Matched. The
  stage waiting on the viewer's organisation is amber, so buyers and suppliers see different calls to action
  on the same order.

## Security choices

- Access tokens are held in memory only. The rotating refresh token is kept in `sessionStorage` so a reload does
  not sign the user out; it is revoked on sign-out. A future step is to move it to an httpOnly cookie.
- Served by nginx with a strict Content-Security-Policy; the API is proxied on the same origin, so no CORS is
  needed in production.
- Create actions send an `Idempotency-Key`, so double clicks and retries cannot create duplicates.
