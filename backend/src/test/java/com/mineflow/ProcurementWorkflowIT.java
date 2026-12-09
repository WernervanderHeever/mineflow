package com.mineflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;

import com.fasterxml.jackson.databind.JsonNode;
import com.mineflow.support.AbstractIntegrationTest;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Specification section 17.4: the complete MVP workflow across two separate organisations,
 * driven entirely through the public API.
 */
class ProcurementWorkflowIT extends AbstractIntegrationTest {

    @Test
    void completeProcureToReconcileWorkflow() throws Exception {
        // 1-3. Register a mining operator and a supplier, approve both, establish the relationship.
        Org operator = registerActiveOrganisation("Rand Platinum Mine", "MINING_OPERATOR");
        Org supplier = registerActiveOrganisation("Highveld Bearings", "SUPPLIER");
        String warehouseToken = addUser(operator, "WAREHOUSE_MANAGER");
        String financeToken = addUser(operator, "FINANCE_MANAGER");
        String supplierCode = "VEND-" + UUID.randomUUID().toString().substring(0, 6);

        JsonNode relationship = postJson("/api/v1/supplier-relationships", operator.token(),
                Map.of("supplierTenantId", supplier.tenantId(), "supplierCode", supplierCode), 201);
        assertThat(relationship.get("status").asText()).isEqualTo("PENDING");
        postEmpty("/api/v1/supplier-relationships/" + relationship.get("id").asText() + "/accept", supplier.token(), 200);

        // 4. Create a purchase order (spec example: 20 x R1,250 at 15% = R28,750).
        String orderNumber = "PO-" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> orderBody = Map.of(
                "supplierTenantId", supplier.tenantId(),
                "externalReference", "SAP-" + orderNumber,
                "orderNumber", orderNumber,
                "orderDate", "2026-12-08",
                "currencyCode", "ZAR",
                "items", List.of(Map.of("lineNumber", 1, "itemCode", "BRG-001", "description", "Industrial bearing",
                        "quantity", 20, "unitOfMeasure", "EA", "unitPrice", 1250.00, "taxRate", 15.00)));
        JsonNode po = postJson("/api/v1/purchase-orders", operator.token(), orderBody, 201);
        String poId = po.get("id").asText();
        String lineId = po.get("items").get(0).get("id").asText();
        assertThat(po.get("status").asText()).isEqualTo("DRAFT");
        assertThat(po.get("totalAmount").decimalValue()).isEqualByComparingTo("28750");

        // Warehouse users cannot create orders; suppliers cannot see drafts.
        postJson("/api/v1/purchase-orders", warehouseToken, orderBody, 403);
        getJson("/api/v1/purchase-orders/" + poId, supplier.token(), 404);

        // 5-6. Submit; supplier confirms.
        assertThat(postEmpty("/api/v1/purchase-orders/" + poId + "/submit", operator.token(), 200)
                .get("status").asText()).isEqualTo("SUBMITTED");
        JsonNode confirmation = postJson("/api/v1/purchase-orders/" + poId + "/confirm", supplier.token(), Map.of(
                "accepted", true, "supplierReference", "SUP-PO-8821", "estimatedDeliveryDate", "2026-12-15",
                "comments", "Order accepted."), 200);
        assertThat(confirmation.get("status").asText()).isEqualTo("ACKNOWLEDGED");
        assertThat(confirmation.get("supplierReference").asText()).isEqualTo("SUP-PO-8821");

        // 7-8. Supplier schedules and dispatches a delivery. Over-shipping is refused.
        postJson("/api/v1/deliveries", supplier.token(), Map.of("purchaseOrderId", poId,
                "items", List.of(Map.of("purchaseOrderItemId", lineId, "quantity", 21))), 422);
        JsonNode delivery = postJson("/api/v1/deliveries", supplier.token(), Map.of("purchaseOrderId", poId,
                "expectedDate", "2026-12-15T08:00:00Z", "carrier", "Karoo Freight",
                "items", List.of(Map.of("purchaseOrderItemId", lineId, "quantity", 20))), 201);
        String deliveryId = delivery.get("id").asText();
        assertThat(postEmpty("/api/v1/deliveries/" + deliveryId + "/dispatch", supplier.token(), 200)
                .get("status").asText()).isEqualTo("DISPATCHED");

        // 9. Warehouse records goods received: 18 accepted, 2 damaged.
        JsonNode grn = postJson("/api/v1/goods-received", warehouseToken, Map.of(
                "purchaseOrderId", poId, "deliveryId", deliveryId, "receiptReference", "GRN-" + orderNumber,
                "items", List.of(Map.of("purchaseOrderItemId", lineId, "quantityReceived", 18, "quantityRejected", 2,
                        "rejectionReason", "Two units damaged."))), 201);
        assertThat(grn.get("items").get(0).get("quantityReceived").decimalValue()).isEqualByComparingTo("18");
        assertThat(getJson("/api/v1/purchase-orders/" + poId, operator.token(), 200).get("status").asText())
                .isEqualTo("PARTIALLY_RECEIVED");
        assertThat(getJson("/api/v1/deliveries/" + deliveryId, supplier.token(), 200).get("status").asText())
                .isEqualTo("DELIVERED");

        // 10-11. Supplier invoices all 20 units: automatic three-way matching flags a quantity mismatch.
        JsonNode invoice1 = postJson("/api/v1/invoices", supplier.token(), invoiceBody(poId, lineId,
                "INV-1-" + orderNumber, 20), 201);
        String invoice1Id = invoice1.get("id").asText();
        JsonNode reconciliation1 = awaitReconciliation(invoice1Id, financeToken);
        assertThat(reconciliation1.get("status").asText()).isEqualTo("EXCEPTIONS");
        assertThat(types(reconciliation1)).contains("QUANTITY_MISMATCH");
        assertThat(getJson("/api/v1/invoices/" + invoice1Id, financeToken, 200).get("status").asText())
                .isEqualTo("DISCREPANCY");

        JsonNode openExceptions = getJson("/api/v1/reconciliation/exceptions", financeToken, 200);
        assertThat(openExceptions.get("totalElements").asLong()).isGreaterThanOrEqualTo(1);

        // 12. Finance reviews and rejects the incorrect invoice.
        postJson("/api/v1/reconciliation/" + reconciliation1.get("id").asText() + "/resolve", warehouseToken,
                Map.of("decision", "REJECT", "comment", "x"), 403);
        JsonNode resolved = postJson("/api/v1/reconciliation/" + reconciliation1.get("id").asText() + "/resolve",
                financeToken, Map.of("decision", "REJECT", "comment", "Invoice quantity exceeds goods received."), 200);
        assertThat(resolved.get("status").asText()).isEqualTo("RESOLVED_REJECTED");
        assertThat(getJson("/api/v1/invoices/" + invoice1Id, supplier.token(), 200).get("status").asText())
                .isEqualTo("REJECTED");

        // Duplicate invoice numbers are refused outright.
        postJson("/api/v1/invoices", supplier.token(), invoiceBody(poId, lineId, "INV-1-" + orderNumber, 18), 409);

        // Corrected invoice for the 18 accepted units matches and is approved.
        JsonNode invoice2 = postJson("/api/v1/invoices", supplier.token(), invoiceBody(poId, lineId,
                "INV-2-" + orderNumber, 18), 201);
        String invoice2Id = invoice2.get("id").asText();
        JsonNode reconciliation2 = awaitReconciliation(invoice2Id, financeToken);
        assertThat(reconciliation2.get("status").asText()).isEqualTo("MATCHED");
        assertThat(reconciliation2.get("discrepancies")).isEmpty();
        postJson("/api/v1/reconciliation/" + reconciliation2.get("id").asText() + "/resolve", financeToken,
                Map.of("decision", "APPROVE", "comment", "Matched."), 200);
        assertThat(getJson("/api/v1/invoices/" + invoice2Id, financeToken, 200).get("status").asText())
                .isEqualTo("APPROVED");

        // 13. Audit history is available for the order.
        JsonNode audit = getJson("/api/v1/audit-events?entityType=PurchaseOrder&entityId=" + poId,
                operator.token(), 200);
        List<String> actions = StreamSupport.stream(audit.get("content").spliterator(), false)
                .map(event -> event.get("action").asText()).toList();
        assertThat(actions).contains("CREATED", "PurchaseOrderSubmitted", "PurchaseOrderConfirmed", "STATUS_CHANGED");

        // Asynchronous notifications reach the supplier through the outbox and RabbitMQ.
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            JsonNode notifications = getJson("/api/v1/notifications", supplier.token(), 200);
            List<String> eventTypes = StreamSupport.stream(notifications.get("content").spliterator(), false)
                    .map(n -> n.get("eventType").asText()).toList();
            assertThat(eventTypes).contains("PurchaseOrderSubmitted");
        });

        // Approved invoices are exported to the customer's finance system via a CSV integration.
        JsonNode integration = postJson("/api/v1/integrations", operator.token(), Map.of(
                "systemType", "CSV_FILE", "integrationName", "Finance export " + orderNumber,
                "environment", "TEST", "configuration", Map.of("autoSubmit", "true")), 201);
        String integrationId = integration.get("id").asText();
        MvcResult export = mockMvc.perform(auth(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .post("/api/v1/integrations/" + integrationId + "/export-invoices"), operator.token())).andReturn();
        assertThat(export.getResponse().getStatus()).isEqualTo(200);
        assertThat(export.getResponse().getContentAsString()).contains("INV-2-" + orderNumber)
                .doesNotContain("INV-1-" + orderNumber);
        assertThat(getJson("/api/v1/invoices/" + invoice2Id, financeToken, 200).get("status").asText())
                .isEqualTo("EXPORTED");

        // ERP purchase orders arrive by CSV file; re-importing the same file creates no duplicates.
        String importedReference = "ERP-" + UUID.randomUUID().toString().substring(0, 8);
        String csv = "external_reference,order_number,order_date,supplier_code,currency_code,line_number,item_code,"
                + "description,quantity,unit_of_measure,unit_price,tax_rate\n"
                + importedReference + "," + importedReference + ",2026-12-09," + supplierCode
                + ",ZAR,1,GSK-1,Gasket,5,EA,10.00,15\n";
        JsonNode firstImport = importCsv(integrationId, operator.token(), csv);
        assertThat(firstImport.get("status").asText()).isEqualTo("SUCCEEDED");
        assertThat(firstImport.get("recordsSucceeded").asInt()).isEqualTo(1);
        JsonNode secondImport = importCsv(integrationId, operator.token(), csv);
        assertThat(secondImport.get("recordsSkipped").asInt()).isEqualTo(1);
        assertThat(secondImport.get("recordsSucceeded").asInt()).isZero();
        JsonNode submittedOrders = getJson("/api/v1/purchase-orders?status=SUBMITTED", supplier.token(), 200);
        assertThat(submittedOrders.get("content").toString()).contains(importedReference);

        // Dashboards reflect the activity.
        JsonNode dashboard = getJson("/api/v1/reports/dashboard", operator.token(), 200);
        assertThat(dashboard.get("buyer").get("purchaseOrdersByStatus").has("PARTIALLY_RECEIVED")).isTrue();
    }

    private Map<String, Object> invoiceBody(String poId, String lineId, String number, int quantity) {
        long subtotal = 1250L * quantity;
        double tax = subtotal * 0.15;
        return Map.of(
                "purchaseOrderId", poId,
                "invoiceNumber", number,
                "invoiceDate", "2026-12-16",
                "currencyCode", "ZAR",
                "subtotal", subtotal,
                "taxAmount", tax,
                "totalAmount", subtotal + tax,
                "items", List.of(Map.of("lineNumber", 1, "purchaseOrderItemId", lineId, "itemCode", "BRG-001",
                        "description", "Industrial bearing", "quantity", quantity, "unitPrice", 1250.00,
                        "taxRate", 15.00)));
    }

    private JsonNode awaitReconciliation(String invoiceId, String token) {
        JsonNode[] holder = new JsonNode[1];
        await().atMost(Duration.ofSeconds(20)).pollInterval(Duration.ofMillis(200)).untilAsserted(() -> {
            JsonNode invoice = getJson("/api/v1/invoices/" + invoiceId, token, 200);
            assertThat(invoice.get("status").asText()).isIn("MATCHED", "DISCREPANCY", "APPROVED");
            holder[0] = getJson("/api/v1/invoices/" + invoiceId + "/reconciliation", token, 200);
        });
        return holder[0];
    }

    private static List<String> types(JsonNode reconciliation) {
        return StreamSupport.stream(reconciliation.get("discrepancies").spliterator(), false)
                .map(d -> d.get("type").asText()).toList();
    }

    private JsonNode importCsv(String integrationId, String token, String csv) throws Exception {
        MockMultipartFile file = new MockMultipartFile("file", "orders.csv", "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));
        return json(mockMvc.perform(auth(multipart("/api/v1/integrations/" + integrationId + "/files").file(file),
                token)).andReturn(), 200);
    }
}
