package com.mineflow.reconciliation.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mineflow.reconciliation.domain.ThreeWayMatcher.Finding;
import com.mineflow.reconciliation.domain.ThreeWayMatcher.InvoiceLine;
import com.mineflow.reconciliation.domain.ThreeWayMatcher.InvoiceSnapshot;
import com.mineflow.reconciliation.domain.ThreeWayMatcher.OrderLine;
import com.mineflow.reconciliation.domain.ThreeWayMatcher.OrderSnapshot;
import com.mineflow.reconciliation.domain.ThreeWayMatcher.Tolerances;

import org.junit.jupiter.api.Test;

class ThreeWayMatcherTest {

    private final ThreeWayMatcher matcher = new ThreeWayMatcher();
    private final UUID supplier = UUID.randomUUID();
    private final UUID lineId = UUID.randomUUID();

    private OrderSnapshot order(String received) {
        return new OrderSnapshot(supplier, "ZAR", List.of(new OrderLine(lineId, 1, "BRG-001", bd("20"), bd("1250"),
                bd("15"), bd(received))));
    }

    private InvoiceSnapshot invoice(String quantity, String unitPrice, String taxRate) {
        BigDecimal lineTotal = bd(quantity).multiply(bd(unitPrice));
        BigDecimal tax = lineTotal.multiply(bd(taxRate)).divide(bd("100"));
        return new InvoiceSnapshot(supplier, "ZAR", lineTotal, tax, lineTotal.add(tax),
                List.of(new InvoiceLine(1, lineId, "BRG-001", bd(quantity), bd(unitPrice), bd(taxRate), lineTotal, tax)));
    }

    private List<Finding> match(OrderSnapshot order, InvoiceSnapshot invoice, Tolerances tolerances) {
        return matcher.match(order, invoice, Map.of(), false, tolerances);
    }

    @Test
    void exactMatchProducesNoFindings() {
        assertThat(match(order("18"), invoice("18", "1250", "15"), Tolerances.strict())).isEmpty();
    }

    @Test
    void invoicingMoreThanReceivedIsQuantityMismatch() {
        List<Finding> findings = match(order("18"), invoice("20", "1250", "15"), Tolerances.strict());
        assertThat(findings).extracting(Finding::type).containsExactly(DiscrepancyType.QUANTITY_MISMATCH);
    }

    @Test
    void quantityToleranceIsConfigurable() {
        Tolerances tolerant = new Tolerances(BigDecimal.ZERO, bd("15"), BigDecimal.ZERO);
        assertThat(match(order("18"), invoice("20", "1250", "15"), tolerant)).isEmpty();
    }

    @Test
    void priceDifferenceOutsideToleranceIsPriceMismatch() {
        assertThat(match(order("20"), invoice("20", "1300", "15"), Tolerances.strict()))
                .extracting(Finding::type).containsExactly(DiscrepancyType.PRICE_MISMATCH);
        Tolerances fivePercent = new Tolerances(bd("5"), BigDecimal.ZERO, BigDecimal.ZERO);
        assertThat(match(order("20"), invoice("20", "1300", "15"), fivePercent)).isEmpty();
    }

    @Test
    void taxRateDifferenceIsTaxMismatch() {
        assertThat(match(order("20"), invoice("20", "1250", "14"), Tolerances.strict()))
                .extracting(Finding::type).contains(DiscrepancyType.TAX_MISMATCH);
    }

    @Test
    void missingGoodsReceiptIsFlagged() {
        assertThat(match(order("0"), invoice("20", "1250", "15"), Tolerances.strict()))
                .extracting(Finding::type).containsExactly(DiscrepancyType.MISSING_GOODS_RECEIVED);
    }

    @Test
    void currencySupplierAndDuplicateChecks() {
        InvoiceSnapshot base = invoice("20", "1250", "15");
        InvoiceSnapshot otherSupplierUsd = new InvoiceSnapshot(UUID.randomUUID(), "USD", base.subtotal(),
                base.taxAmount(), base.totalAmount(), base.lines());
        List<Finding> findings = matcher.match(order("20"), otherSupplierUsd, Map.of(), true, Tolerances.strict());
        assertThat(findings).extracting(Finding::type).contains(DiscrepancyType.SUPPLIER_MISMATCH,
                DiscrepancyType.CURRENCY_MISMATCH, DiscrepancyType.DUPLICATE_INVOICE);
    }

    @Test
    void wrongStatedTotalIsTotalMismatch() {
        InvoiceSnapshot base = invoice("20", "1250", "15");
        InvoiceSnapshot wrongTotal = new InvoiceSnapshot(supplier, "ZAR", base.subtotal(), base.taxAmount(),
                base.totalAmount().add(BigDecimal.TEN), base.lines());
        assertThat(match(order("20"), wrongTotal, Tolerances.strict()))
                .extracting(Finding::type).containsExactly(DiscrepancyType.TOTAL_MISMATCH);
        Tolerances amountTolerance = new Tolerances(BigDecimal.ZERO, BigDecimal.ZERO, bd("10"));
        assertThat(match(order("20"), wrongTotal, amountTolerance)).isEmpty();
    }

    @Test
    void quantitiesAlreadyInvoicedElsewhereReduceWhatCanBeBilled() {
        List<Finding> findings = matcher.match(order("20"), invoice("15", "1250", "15"), Map.of(lineId, bd("10")),
                false, Tolerances.strict());
        assertThat(findings).extracting(Finding::type).containsExactly(DiscrepancyType.QUANTITY_MISMATCH);
    }

    @Test
    void unmatchedItemIsItemMismatch() {
        InvoiceSnapshot unknown = new InvoiceSnapshot(supplier, "ZAR", bd("100"), bd("15"), bd("115"),
                List.of(new InvoiceLine(1, null, "UNKNOWN", bd("1"), bd("100"), bd("15"), bd("100"), bd("15"))));
        assertThat(match(order("20"), unknown, Tolerances.strict()))
                .extracting(Finding::type).containsExactly(DiscrepancyType.ITEM_MISMATCH);
    }

    @Test
    void missingPurchaseOrderIsFlagged() {
        assertThat(matcher.match(null, invoice("1", "1", "0"), Map.of(), false, Tolerances.strict()))
                .extracting(Finding::type).containsExactly(DiscrepancyType.MISSING_PURCHASE_ORDER);
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
