package com.mineflow.procurement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import com.mineflow.common.exception.BusinessRuleException;
import com.mineflow.common.exception.InvalidStateTransitionException;

import org.junit.jupiter.api.Test;

class PurchaseOrderTest {

    private static PurchaseOrder newOrder() {
        PurchaseOrder po = new PurchaseOrder(UUID.randomUUID(), UUID.randomUUID(), "API", "SAP-PO-100025",
                "PO-100025", LocalDate.of(2026, 12, 8), "ZAR", UUID.randomUUID());
        po.addItem(1, "BRG-001", "Industrial bearing", new BigDecimal("20"), "EA", new BigDecimal("1250.00"),
                new BigDecimal("15.00"));
        return po;
    }

    @Test
    void totalsMatchSpecificationExample() {
        PurchaseOrder po = newOrder();
        assertThat(po.getSubtotal()).isEqualByComparingTo("25000");
        assertThat(po.getTaxAmount()).isEqualByComparingTo("3750");
        assertThat(po.getTotalAmount()).isEqualByComparingTo("28750");
        assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.DRAFT);
    }

    @Test
    void fractionalAmountsUseDecimalArithmetic() {
        PurchaseOrder po = new PurchaseOrder(UUID.randomUUID(), UUID.randomUUID(), "API", null, "PO-1",
                LocalDate.now(), "ZAR", null);
        po.addItem(1, "X", "Item", new BigDecimal("3"), "EA", new BigDecimal("0.10"), new BigDecimal("15"));
        assertThat(po.getSubtotal()).isEqualByComparingTo("0.30");
        assertThat(po.getTaxAmount()).isEqualByComparingTo("0.045");
        assertThat(po.getTotalAmount()).isEqualByComparingTo("0.345");
    }

    @Test
    void receiptsMovePartiallyThenFullyReceived() {
        PurchaseOrder po = newOrder();
        po.submit();
        po.acknowledge("SUP-1", LocalDate.now(), "ok");
        UUID itemId = po.getItems().get(0).getId();

        po.applyReceipt(itemId, new BigDecimal("18"), new BigDecimal("2"));
        po.refreshReceiptStatus();
        assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.PARTIALLY_RECEIVED);
        assertThat(po.getItems().get(0).outstandingQuantity()).isEqualByComparingTo("2");

        po.applyReceipt(itemId, new BigDecimal("2"), BigDecimal.ZERO);
        po.refreshReceiptStatus();
        assertThat(po.getStatus()).isEqualTo(PurchaseOrderStatus.FULLY_RECEIVED);
    }

    @Test
    void overReceiptIsRejected() {
        PurchaseOrder po = newOrder();
        po.submit();
        po.acknowledge(null, null, null);
        UUID itemId = po.getItems().get(0).getId();
        assertThatThrownBy(() -> po.applyReceipt(itemId, new BigDecimal("21"), BigDecimal.ZERO))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void receiptsAreRejectedBeforeSupplierConfirmation() {
        PurchaseOrder po = newOrder();
        po.submit();
        UUID itemId = po.getItems().get(0).getId();
        assertThatThrownBy(() -> po.applyReceipt(itemId, BigDecimal.ONE, BigDecimal.ZERO))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void cannotCancelAfterReceipts() {
        PurchaseOrder po = newOrder();
        po.submit();
        po.acknowledge(null, null, null);
        po.applyReceipt(po.getItems().get(0).getId(), BigDecimal.ONE, BigDecimal.ZERO);
        po.refreshReceiptStatus();
        assertThatThrownBy(() -> po.cancel("no longer needed")).isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void cannotSubmitTwiceOrEditAfterSubmission() {
        PurchaseOrder po = newOrder();
        po.submit();
        assertThatThrownBy(po::submit).isInstanceOf(InvalidStateTransitionException.class);
        assertThatThrownBy(() -> po.addItem(2, "Y", "Other", BigDecimal.ONE, "EA", BigDecimal.ONE, BigDecimal.ZERO))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void duplicateLineNumbersAreRejected() {
        PurchaseOrder po = newOrder();
        assertThatThrownBy(() -> po.addItem(1, "Y", "Other", BigDecimal.ONE, "EA", BigDecimal.ONE, BigDecimal.ZERO))
                .isInstanceOf(BusinessRuleException.class);
    }
}
