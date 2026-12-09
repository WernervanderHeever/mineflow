package com.mineflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.mineflow.support.AbstractIntegrationTest;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Duplicate transaction protection (spec 7.4, 10.1, 17.3).
 */
class IdempotencyIT extends AbstractIntegrationTest {

    @Test
    void retriedRequestsReturnTheOriginalResultAndCreateNothingNew() throws Exception {
        Org operator = registerActiveOrganisation("Idempotent Operator", "MINING_OPERATOR");
        Org supplier = registerActiveOrganisation("Idempotent Supplier", "SUPPLIER");
        JsonNode relationship = postJson("/api/v1/supplier-relationships", operator.token(),
                Map.of("supplierTenantId", supplier.tenantId()), 201);
        postEmpty("/api/v1/supplier-relationships/" + relationship.get("id").asText() + "/accept", supplier.token(), 200);

        String key = UUID.randomUUID().toString();
        String externalReference = "SAP-" + UUID.randomUUID().toString().substring(0, 8);
        Map<String, Object> body = order(supplier.tenantId(), externalReference);

        MvcResult first = create(operator.token(), key, body);
        MvcResult retry = create(operator.token(), key, body);
        assertThat(first.getResponse().getStatus()).isEqualTo(201);
        assertThat(retry.getResponse().getStatus()).isEqualTo(201);
        assertThat(retry.getResponse().getHeader("Idempotent-Replayed")).isEqualTo("true");
        assertThat(json(retry, 201).get("id").asText()).isEqualTo(json(first, 201).get("id").asText());

        // Same key, different payload: refused.
        Map<String, Object> different = order(supplier.tenantId(), "SAP-OTHER-" + UUID.randomUUID());
        assertThat(create(operator.token(), key, different).getResponse().getStatus()).isEqualTo(422);

        // New key but the same external reference: the business key still prevents a duplicate import.
        Map<String, Object> sameExternalReference = order(supplier.tenantId(), externalReference);
        assertThat(create(operator.token(), UUID.randomUUID().toString(), sameExternalReference).getResponse()
                .getStatus()).isEqualTo(409);

        JsonNode list = getJson("/api/v1/purchase-orders", operator.token(), 200);
        assertThat(list.get("totalElements").asLong()).isEqualTo(1);
    }

    private MvcResult create(String token, String key, Map<String, Object> body) throws Exception {
        return mockMvc.perform(auth(post("/api/v1/purchase-orders"), token)
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(write(body))).andReturn();
    }

    private static Map<String, Object> order(UUID supplierTenantId, String externalReference) {
        return Map.of(
                "supplierTenantId", supplierTenantId,
                "externalReference", externalReference,
                "orderNumber", "PO-" + UUID.randomUUID().toString().substring(0, 8),
                "orderDate", "2026-12-08",
                "currencyCode", "ZAR",
                "items", List.of(Map.of("lineNumber", 1, "itemCode", "X-1", "description", "Item", "quantity", 1,
                        "unitOfMeasure", "EA", "unitPrice", 10, "taxRate", 15)));
    }
}
