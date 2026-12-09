package com.mineflow.integration.infrastructure.connector.csv;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mineflow.integration.application.connector.CanonicalPurchaseOrder;
import com.mineflow.integration.application.connector.ConnectionTestResult;
import com.mineflow.integration.application.connector.ConnectorContext;
import com.mineflow.integration.application.connector.InvoiceExportTarget;
import com.mineflow.integration.application.connector.PurchaseOrderBatch;
import com.mineflow.integration.application.connector.PurchaseOrderFileSource;
import com.mineflow.integration.domain.IntegrationEnums.Capability;
import com.mineflow.integration.domain.IntegrationEnums.SystemType;
import com.mineflow.invoicing.application.InvoiceFacade.InvoiceView;
import com.mineflow.invoicing.application.InvoiceFacade.LineView;

import org.springframework.stereotype.Component;

/**
 * File-based exchange: imports purchase orders from CSV and exports approved invoices as CSV.
 * One row per order line; rows sharing an external_reference form one purchase order.
 *
 * <pre>
 * external_reference,order_number,order_date,supplier_code,currency_code,line_number,item_code,
 * description,quantity,unit_of_measure,unit_price,tax_rate
 * </pre>
 */
@Component
public class CsvFileConnector implements PurchaseOrderFileSource, InvoiceExportTarget {

    static final List<String> PO_COLUMNS = List.of("external_reference", "order_number", "order_date",
            "supplier_code", "currency_code", "line_number", "item_code", "description", "quantity",
            "unit_of_measure", "unit_price", "tax_rate");

    static final List<String> INVOICE_COLUMNS = List.of("invoice_id", "invoice_number", "invoice_date",
            "supplier_tenant_id", "purchase_order_id", "currency_code", "subtotal", "tax_amount", "total_amount",
            "line_number", "item_code", "description", "quantity", "unit_price", "tax_rate", "line_total",
            "line_tax_amount");

    @Override
    public SystemType systemType() {
        return SystemType.CSV_FILE;
    }

    @Override
    public Set<Capability> capabilities() {
        return EnumSet.of(Capability.TEST_CONNECTION, Capability.IMPORT_PURCHASE_ORDERS, Capability.EXPORT_INVOICES);
    }

    @Override
    public List<String> validateConfiguration(ConnectorContext context) {
        List<String> errors = new ArrayList<>();
        String delimiter = context.config("delimiter", ",");
        if (delimiter.length() != 1) {
            errors.add("delimiter must be a single character");
        }
        return errors;
    }

    @Override
    public ConnectionTestResult testConnection(ConnectorContext context) {
        return ConnectionTestResult.ok("File-based integration: no remote connection is required.");
    }

    @Override
    public PurchaseOrderBatch parsePurchaseOrders(ConnectorContext context, byte[] content) {
        List<String> errors = new ArrayList<>();
        List<List<String>> rows;
        try {
            rows = CsvCodec.parse(new String(content, StandardCharsets.UTF_8), context.config("delimiter", ",").charAt(0));
        } catch (IllegalArgumentException e) {
            return new PurchaseOrderBatch(List.of(), List.of("File could not be parsed: " + e.getMessage()));
        }
        if (rows.isEmpty()) {
            return new PurchaseOrderBatch(List.of(), List.of("File is empty"));
        }

        Map<String, Integer> header = new HashMap<>();
        List<String> headerRow = rows.get(0);
        for (int i = 0; i < headerRow.size(); i++) {
            header.put(headerRow.get(i).trim().toLowerCase(), i);
        }
        List<String> missing = PO_COLUMNS.stream().filter(column -> !header.containsKey(column)).toList();
        if (!missing.isEmpty()) {
            return new PurchaseOrderBatch(List.of(), List.of("Missing required columns: " + missing));
        }

        Map<String, OrderBuilder> orders = new LinkedHashMap<>();
        for (int r = 1; r < rows.size(); r++) {
            List<String> row = rows.get(r);
            int lineNo = r + 1;
            if (row.stream().allMatch(String::isBlank)) {
                continue;
            }
            String reference = value(row, header, "external_reference");
            if (reference.isEmpty()) {
                errors.add("Row " + lineNo + ": external_reference is required");
                continue;
            }
            OrderBuilder order = orders.computeIfAbsent(reference, ref -> new OrderBuilder(ref));
            try {
                order.accept(row, header);
            } catch (IllegalArgumentException | DateTimeParseException | ArithmeticException e) {
                order.failed = true;
                errors.add("Row " + lineNo + " (" + reference + "): " + e.getMessage());
            }
        }

        List<CanonicalPurchaseOrder> result = new ArrayList<>();
        for (OrderBuilder builder : orders.values()) {
            if (builder.failed) {
                errors.add("Purchase order " + builder.reference + " skipped because of row errors");
            } else {
                result.add(builder.build());
            }
        }
        return new PurchaseOrderBatch(result, errors);
    }

    @Override
    public ExportFile exportInvoices(ConnectorContext context, List<InvoiceView> invoices) {
        StringBuilder csv = new StringBuilder(CsvCodec.formatRow(INVOICE_COLUMNS));
        for (InvoiceView invoice : invoices) {
            for (LineView line : invoice.lines()) {
                csv.append(CsvCodec.formatRow(List.of(
                        invoice.id().toString(), invoice.invoiceNumber(), invoice.invoiceDate().toString(),
                        invoice.supplierTenantId().toString(), invoice.purchaseOrderId().toString(),
                        invoice.currencyCode(), plain(invoice.subtotal()), plain(invoice.taxAmount()),
                        plain(invoice.totalAmount()), String.valueOf(line.lineNumber()), line.itemCode(),
                        line.description() == null ? "" : line.description(), plain(line.quantity()),
                        plain(line.unitPrice()), plain(line.taxRate()), plain(line.lineTotal()),
                        plain(line.taxAmount()))));
            }
        }
        String fileName = "mineflow-approved-invoices-" + LocalDate.now() + ".csv";
        return new ExportFile(fileName, "text/csv", csv.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static String plain(BigDecimal value) {
        return value == null ? "" : value.toPlainString();
    }

    private static String value(List<String> row, Map<String, Integer> header, String column) {
        Integer index = header.get(column);
        return index == null || index >= row.size() ? "" : row.get(index).trim();
    }

    private static final class OrderBuilder {

        private final String reference;
        private String orderNumber;
        private LocalDate orderDate;
        private String supplierCode;
        private String currencyCode;
        private final List<CanonicalPurchaseOrder.Line> lines = new ArrayList<>();
        private boolean failed;

        private OrderBuilder(String reference) {
            this.reference = reference;
        }

        void accept(List<String> row, Map<String, Integer> header) {
            String number = required(row, header, "order_number");
            LocalDate date = LocalDate.parse(required(row, header, "order_date"));
            String supplier = required(row, header, "supplier_code");
            String currency = required(row, header, "currency_code").toUpperCase();
            if (!currency.matches("^[A-Z]{3}$")) {
                throw new IllegalArgumentException("currency_code must be a 3-letter ISO code");
            }
            if (orderNumber == null) {
                orderNumber = number;
                orderDate = date;
                supplierCode = supplier;
                currencyCode = currency;
            } else if (!orderNumber.equals(number) || !supplierCode.equals(supplier) || !currencyCode.equals(currency)) {
                throw new IllegalArgumentException("order header fields differ between rows of the same order");
            }
            BigDecimal quantity = decimal(row, header, "quantity");
            if (quantity.signum() <= 0) {
                throw new IllegalArgumentException("quantity must be greater than zero");
            }
            lines.add(new CanonicalPurchaseOrder.Line(
                    Integer.parseInt(required(row, header, "line_number")),
                    required(row, header, "item_code"),
                    required(row, header, "description"),
                    quantity,
                    required(row, header, "unit_of_measure"),
                    decimal(row, header, "unit_price"),
                    decimal(row, header, "tax_rate")));
        }

        CanonicalPurchaseOrder build() {
            return new CanonicalPurchaseOrder(reference, orderNumber, orderDate, supplierCode, currencyCode,
                    List.copyOf(lines));
        }

        private static String required(List<String> row, Map<String, Integer> header, String column) {
            String value = value(row, header, column);
            if (value.isEmpty()) {
                throw new IllegalArgumentException(column + " is required");
            }
            return value;
        }

        private static BigDecimal decimal(List<String> row, Map<String, Integer> header, String column) {
            try {
                return new BigDecimal(required(row, header, column));
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(column + " must be a number");
            }
        }
    }
}
