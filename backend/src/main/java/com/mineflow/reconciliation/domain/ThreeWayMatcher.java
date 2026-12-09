package com.mineflow.reconciliation.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pure three-way matching: purchase order vs goods received vs supplier invoice. Has no framework
 * dependencies so the rules can be unit-tested exhaustively. Tolerances are configuration, never
 * hard-coded assumptions.
 */
public final class ThreeWayMatcher {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public record OrderLine(UUID id, int lineNumber, String itemCode, BigDecimal quantity, BigDecimal unitPrice,
                            BigDecimal taxRate, BigDecimal quantityReceived) {
    }

    public record OrderSnapshot(UUID supplierTenantId, String currencyCode, List<OrderLine> lines) {
    }

    public record InvoiceLine(int lineNumber, UUID orderLineId, String itemCode, BigDecimal quantity,
                              BigDecimal unitPrice, BigDecimal taxRate, BigDecimal lineTotal, BigDecimal taxAmount) {
    }

    public record InvoiceSnapshot(UUID supplierTenantId, String currencyCode, BigDecimal subtotal,
                                  BigDecimal taxAmount, BigDecimal totalAmount, List<InvoiceLine> lines) {
    }

    public record Tolerances(BigDecimal pricePercent, BigDecimal quantityPercent, BigDecimal amountAbsolute) {

        public static Tolerances strict() {
            return new Tolerances(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO);
        }
    }

    public record Finding(DiscrepancyType type, String lineReference, String expected, String actual,
                          String message) {
    }

    public List<Finding> match(OrderSnapshot order, InvoiceSnapshot invoice,
                               Map<UUID, BigDecimal> quantitiesInvoicedElsewhere, boolean possibleDuplicate,
                               Tolerances tolerances) {
        List<Finding> findings = new ArrayList<>();
        if (order == null) {
            findings.add(new Finding(DiscrepancyType.MISSING_PURCHASE_ORDER, null, null, null,
                    "The invoice does not reference a known purchase order."));
            return findings;
        }
        if (possibleDuplicate) {
            findings.add(new Finding(DiscrepancyType.DUPLICATE_INVOICE, null, null, null,
                    "Another invoice from this supplier has the same date and total amount."));
        }
        if (!order.supplierTenantId().equals(invoice.supplierTenantId())) {
            findings.add(new Finding(DiscrepancyType.SUPPLIER_MISMATCH, null, String.valueOf(order.supplierTenantId()),
                    String.valueOf(invoice.supplierTenantId()), "The invoice was issued by a different supplier."));
        }
        if (!order.currencyCode().equals(invoice.currencyCode())) {
            findings.add(new Finding(DiscrepancyType.CURRENCY_MISMATCH, null, order.currencyCode(),
                    invoice.currencyCode(), "Invoice currency differs from the purchase order currency."));
        }

        boolean anythingReceived = order.lines().stream().anyMatch(line -> line.quantityReceived().signum() > 0);
        if (!anythingReceived) {
            findings.add(new Finding(DiscrepancyType.MISSING_GOODS_RECEIVED, null, null, null,
                    "No goods have been received against this purchase order."));
        }

        Map<UUID, OrderLine> orderLines = order.lines().stream()
                .collect(Collectors.toMap(OrderLine::id, Function.identity()));
        Map<UUID, BigDecimal> invoicedOnThisInvoice = new LinkedHashMap<>();

        for (InvoiceLine line : invoice.lines()) {
            String reference = "invoice line " + line.lineNumber();
            OrderLine orderLine = line.orderLineId() == null ? null : orderLines.get(line.orderLineId());
            if (orderLine == null) {
                findings.add(new Finding(DiscrepancyType.ITEM_MISMATCH, reference, null, line.itemCode(),
                        "Item " + line.itemCode() + " could not be matched to a purchase order line."));
                continue;
            }
            invoicedOnThisInvoice.merge(orderLine.id(), line.quantity(), BigDecimal::add);

            if (exceedsPercentTolerance(orderLine.unitPrice(), line.unitPrice(), tolerances.pricePercent())) {
                findings.add(new Finding(DiscrepancyType.PRICE_MISMATCH, reference, plain(orderLine.unitPrice()),
                        plain(line.unitPrice()), "Unit price differs from the purchase order line "
                        + orderLine.lineNumber() + "."));
            }
            if (orderLine.taxRate().compareTo(line.taxRate()) != 0) {
                findings.add(new Finding(DiscrepancyType.TAX_MISMATCH, reference, plain(orderLine.taxRate()),
                        plain(line.taxRate()), "Tax rate differs from the purchase order line "
                        + orderLine.lineNumber() + "."));
            }
        }

        if (anythingReceived) {
            for (Map.Entry<UUID, BigDecimal> entry : invoicedOnThisInvoice.entrySet()) {
                OrderLine orderLine = orderLines.get(entry.getKey());
                BigDecimal billedElsewhere = quantitiesInvoicedElsewhere.getOrDefault(entry.getKey(), BigDecimal.ZERO);
                BigDecimal billable = orderLine.quantityReceived().subtract(billedElsewhere).max(BigDecimal.ZERO);
                BigDecimal allowed = billable.add(percentOf(billable, tolerances.quantityPercent()));
                if (entry.getValue().compareTo(allowed) > 0) {
                    findings.add(new Finding(DiscrepancyType.QUANTITY_MISMATCH, "order line " + orderLine.lineNumber(),
                            plain(billable), plain(entry.getValue()),
                            "Invoiced quantity exceeds the received quantity not yet invoiced."));
                }
            }
        }

        BigDecimal computedSubtotal = invoice.lines().stream().map(InvoiceLine::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal computedTax = invoice.lines().stream().map(InvoiceLine::taxAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (exceedsAbsoluteTolerance(computedSubtotal, invoice.subtotal(), tolerances.amountAbsolute())) {
            findings.add(new Finding(DiscrepancyType.TOTAL_MISMATCH, "invoice subtotal", plain(computedSubtotal),
                    plain(invoice.subtotal()), "Stated subtotal does not equal the sum of the invoice lines."));
        }
        if (exceedsAbsoluteTolerance(computedTax, invoice.taxAmount(), tolerances.amountAbsolute())) {
            findings.add(new Finding(DiscrepancyType.TAX_MISMATCH, "invoice tax", plain(computedTax),
                    plain(invoice.taxAmount()), "Stated tax amount does not equal the tax calculated on the lines."));
        }
        BigDecimal expectedTotal = invoice.subtotal().add(invoice.taxAmount());
        if (exceedsAbsoluteTolerance(expectedTotal, invoice.totalAmount(), tolerances.amountAbsolute())) {
            findings.add(new Finding(DiscrepancyType.TOTAL_MISMATCH, "invoice total", plain(expectedTotal),
                    plain(invoice.totalAmount()), "Stated total does not equal subtotal plus tax."));
        }
        return findings;
    }

    private static boolean exceedsPercentTolerance(BigDecimal expected, BigDecimal actual, BigDecimal percent) {
        BigDecimal difference = actual.subtract(expected).abs();
        return difference.compareTo(percentOf(expected.abs(), percent)) > 0;
    }

    private static boolean exceedsAbsoluteTolerance(BigDecimal expected, BigDecimal actual, BigDecimal tolerance) {
        return actual.subtract(expected).abs().compareTo(tolerance) > 0;
    }

    private static BigDecimal percentOf(BigDecimal amount, BigDecimal percent) {
        return amount.multiply(percent).divide(HUNDRED, 8, RoundingMode.HALF_UP);
    }

    private static String plain(BigDecimal value) {
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }
}
