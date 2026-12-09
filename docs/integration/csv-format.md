# CSV file integration

For ERPs without a usable API, purchase orders can be exchanged as CSV files through a `CSV_FILE` integration
(`POST /api/v1/integrations/{id}/files`, multipart field `file`).

## Purchase order import

UTF-8, comma-separated (configurable with the `delimiter` setting), header row required, one row per order
line. Rows with the same `external_reference` form one purchase order.

| Column | Example | Notes |
|---|---|---|
| external_reference | `SAP-PO-100025` | ERP identifier; re-importing it is skipped, not duplicated |
| order_number | `PO-100025` | Unique per customer |
| order_date | `2026-12-08` | ISO date |
| supplier_code | `VEND-0042` | The `supplierCode` on your supplier relationship |
| currency_code | `ZAR` | ISO 4217 |
| line_number | `1` | Unique within the order |
| item_code | `BRG-001` | |
| description | `Industrial bearing` | Quote values that contain commas |
| quantity | `20` | > 0 |
| unit_of_measure | `EA` | |
| unit_price | `1250.00` | Excluding tax |
| tax_rate | `15` | Percent |

Settings: `autoSubmit` (`true` submits imported orders to the supplier immediately), `delimiter`.

If any row of an order is invalid, the whole order is skipped and reported in the run log
(`GET /api/v1/integrations/{id}/logs`). Other orders in the file are still imported.

## Approved invoice export

`POST /api/v1/integrations/{id}/export-invoices` returns a CSV with one row per invoice line for every
`APPROVED` invoice and marks those invoices `EXPORTED`. Values that a spreadsheet would treat as formulas are
neutralised.
