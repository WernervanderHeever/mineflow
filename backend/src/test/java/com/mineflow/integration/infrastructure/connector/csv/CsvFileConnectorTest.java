package com.mineflow.integration.infrastructure.connector.csv;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mineflow.integration.application.connector.ConnectorContext;
import com.mineflow.integration.application.connector.PurchaseOrderBatch;

import org.junit.jupiter.api.Test;

class CsvFileConnectorTest {

    private final CsvFileConnector connector = new CsvFileConnector();
    private final ConnectorContext context = new ConnectorContext(UUID.randomUUID(), UUID.randomUUID(), Map.of(),
            Map.of(), null);

    private static final String HEADER = String.join(",", CsvFileConnector.PO_COLUMNS) + "\n";

    @Test
    void groupsRowsIntoOrdersAndHandlesQuotedFields() {
        String csv = HEADER
                + "SAP-1,PO-1,2026-12-08,VEND-01,ZAR,1,BRG-001,\"Bearing, industrial \"\"heavy\"\"\",20,EA,1250.00,15\n"
                + "SAP-1,PO-1,2026-12-08,VEND-01,ZAR,2,BLT-010,Bolt,100,EA,4.50,15\r\n"
                + "SAP-2,PO-2,2026-12-09,VEND-01,zar,1,GSK-1,Gasket,5,EA,10,15\n";
        PurchaseOrderBatch batch = connector.parsePurchaseOrders(context, csv.getBytes(StandardCharsets.UTF_8));

        assertThat(batch.errors()).isEmpty();
        assertThat(batch.orders()).hasSize(2);
        assertThat(batch.orders().get(0).lines()).hasSize(2);
        assertThat(batch.orders().get(0).lines().get(0).description()).isEqualTo("Bearing, industrial \"heavy\"");
        assertThat(batch.orders().get(0).lines().get(1).unitPrice()).isEqualByComparingTo(new BigDecimal("4.50"));
        assertThat(batch.orders().get(1).currencyCode()).isEqualTo("ZAR");
    }

    @Test
    void invalidRowsSkipTheWholeOrderAndAreReported() {
        String csv = HEADER
                + "SAP-1,PO-1,2026-12-08,VEND-01,ZAR,1,BRG-001,Bearing,abc,EA,1250.00,15\n"
                + "SAP-1,PO-1,2026-12-08,VEND-01,ZAR,2,BLT-010,Bolt,100,EA,4.50,15\n"
                + "SAP-2,PO-2,2026-12-09,VEND-01,ZAR,1,GSK-1,Gasket,5,EA,10,15\n";
        PurchaseOrderBatch batch = connector.parsePurchaseOrders(context, csv.getBytes(StandardCharsets.UTF_8));

        assertThat(batch.orders()).extracting(order -> order.externalReference()).containsExactly("SAP-2");
        assertThat(batch.errors()).anyMatch(error -> error.contains("quantity must be a number"));
        assertThat(batch.errors()).anyMatch(error -> error.contains("SAP-1 skipped"));
    }

    @Test
    void missingColumnsAreReported() {
        PurchaseOrderBatch batch = connector.parsePurchaseOrders(context,
                "external_reference,order_number\nA,B\n".getBytes(StandardCharsets.UTF_8));
        assertThat(batch.orders()).isEmpty();
        assertThat(batch.errors().get(0)).startsWith("Missing required columns");
    }

    @Test
    void exportNeutralisesSpreadsheetFormulas() {
        assertThat(CsvCodec.escape("=HYPERLINK(\"x\")")).startsWith("\"'=");
        assertThat(CsvCodec.escape("-12.50")).isEqualTo("-12.50");
        assertThat(CsvCodec.formatRow(List.of("a", "b,c"))).isEqualTo("a,\"b,c\"\r\n");
    }
}
