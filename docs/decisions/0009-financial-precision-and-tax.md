# ADR-0009: Financial precision and tax handling

**Status:** Accepted

## Decision
- All amounts, prices and quantities are `BigDecimal` in Java and `NUMERIC(19,4)` in PostgreSQL (tax rates
  `NUMERIC(9,4)`). Floating-point types are never used for money.
- Rounding: `HALF_UP` to 4 decimal places at each line (`line_total = quantity × unit_price`,
  `line_tax = line_total × rate / 100`). Order and invoice totals are sums of rounded lines. Rounding to the
  currency's minor unit (2 dp for ZAR) happens at presentation and export time.
- Tax is a **per-line rate supplied by the source document**. MineFlow does not determine tax: it checks that
  invoice tax rates match the order's and that stated tax and totals are arithmetically consistent.
- Currency is an ISO 4217 code per document. No currency conversion; a currency difference is a
  reconciliation exception.
- Reconciliation tolerances (price %, quantity %, absolute amount) are per-customer configuration, strict by
  default. Automatic approval is off unless a finance manager enables it, and applies only to fully matched
  invoices.

## Revisit when
Customers need jurisdiction-specific tax rules (for example zero-rated vs exempt VAT classifications under SARS
rules), multi-currency orders, or withholding taxes.
