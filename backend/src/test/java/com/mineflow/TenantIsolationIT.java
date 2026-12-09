package com.mineflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.mineflow.support.AbstractIntegrationTest;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/**
 * Organisation-level data separation, authentication and authorisation (spec 3.3, 14.3, 17.3).
 */
class TenantIsolationIT extends AbstractIntegrationTest {

    @Test
    void organisationsCannotSeeEachOthersData() throws Exception {
        Org operatorA = registerActiveOrganisation("Operator A", "MINING_OPERATOR");
        Org operatorB = registerActiveOrganisation("Operator B", "MINING_OPERATOR");
        Org supplier = registerActiveOrganisation("Supplier S", "SUPPLIER");
        Org unrelatedSupplier = registerActiveOrganisation("Supplier U", "SUPPLIER");

        JsonNode relationship = postJson("/api/v1/supplier-relationships", operatorA.token(),
                Map.of("supplierTenantId", supplier.tenantId()), 201);
        postEmpty("/api/v1/supplier-relationships/" + relationship.get("id").asText() + "/accept", supplier.token(), 200);

        // Operator B has no relationship with the supplier and cannot order from it.
        postJson("/api/v1/purchase-orders", operatorB.token(), order(supplier.tenantId()), 422);

        JsonNode po = postJson("/api/v1/purchase-orders", operatorA.token(), order(supplier.tenantId()), 201);
        String poId = po.get("id").asText();
        postEmpty("/api/v1/purchase-orders/" + poId + "/submit", operatorA.token(), 200);

        // Other organisations get 404 (not 403) so identifiers cannot be probed.
        getJson("/api/v1/purchase-orders/" + poId, operatorB.token(), 404);
        getJson("/api/v1/purchase-orders/" + poId, unrelatedSupplier.token(), 404);
        postJson("/api/v1/purchase-orders/" + poId + "/confirm", unrelatedSupplier.token(), Map.of("accepted", true), 404);
        assertThat(getJson("/api/v1/purchase-orders", operatorB.token(), 200).get("totalElements").asLong()).isZero();

        // The supplier on the order can see it but cannot act as the buyer.
        getJson("/api/v1/purchase-orders/" + poId, supplier.token(), 200);
        postJson("/api/v1/purchase-orders/" + poId + "/cancel", supplier.token(), Map.of("reason", "x"), 403);

        // Organisation profiles and user lists are private.
        getJson("/api/v1/tenants/" + operatorA.tenantId(), operatorB.token(), 404);
        getJson("/api/v1/tenants/" + operatorA.tenantId() + "/users", operatorB.token(), 404);

        // Audit history does not leak across organisations.
        JsonNode audit = getJson("/api/v1/audit-events?entityId=" + poId, operatorB.token(), 200);
        assertThat(audit.get("totalElements").asLong()).isZero();
    }

    @Test
    void authenticationAndRoleChecksAreEnforcedByTheBackend() throws Exception {
        mockMvc.perform(get("/api/v1/purchase-orders")).andExpect(result ->
                assertThat(result.getResponse().getStatus()).isEqualTo(401));
        mockMvc.perform(get("/api/v1/purchase-orders").header("Authorization", "Bearer not-a-token"))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isEqualTo(401));

        Org operator = registerActiveOrganisation("Operator R", "MINING_OPERATOR");
        String auditorToken = addUser(operator, "AUDITOR");
        postJson("/api/v1/purchase-orders", auditorToken, order(UUID.randomUUID()), 403);
        getJson("/api/v1/platform/tenants", operator.token(), 403);

        // Suppliers cannot be given buyer roles.
        Org supplier = registerActiveOrganisation("Supplier R", "SUPPLIER");
        postJson("/api/v1/tenants/" + supplier.tenantId() + "/users", supplier.token(), Map.of(
                "email", uniqueEmail("x"), "password", PASSWORD, "firstName", "A", "lastName", "B",
                "roles", List.of("PROCUREMENT_MANAGER")), 422);
    }

    @Test
    void pendingOrganisationsCannotSignIn() throws Exception {
        String email = uniqueEmail("pending");
        json(mockMvc.perform(post("/api/v1/tenants").contentType(MediaType.APPLICATION_JSON)
                .content(write(Map.of("name", "Pending Co", "organisationType", "SUPPLIER", "admin",
                        Map.of("email", email, "password", PASSWORD, "firstName", "P", "lastName", "Q")))))
                .andReturn(), 201);
        JsonNode problem = json(mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(write(Map.of("email", email, "password", PASSWORD)))).andReturn(), 403);
        assertThat(problem.get("type").asText()).endsWith("/organisation-not-active");

        json(mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(write(Map.of("email", email, "password", "wrong-password-123")))).andReturn(), 401);
    }

    @Test
    void refreshTokensRotateAndReuseIsDetected() throws Exception {
        Org org = registerActiveOrganisation("Refresh Co", "SUPPLIER");
        JsonNode tokens = json(mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(write(Map.of("email", org.adminEmail(), "password", PASSWORD)))).andReturn(), 200);
        String refresh = tokens.get("refreshToken").asText();

        JsonNode rotated = json(mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(write(Map.of("refreshToken", refresh)))).andReturn(), 200);
        assertThat(rotated.get("refreshToken").asText()).isNotEqualTo(refresh);

        // Re-using the old token fails and revokes the rotated one too.
        json(mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(write(Map.of("refreshToken", refresh)))).andReturn(), 401);
        json(mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content(write(Map.of("refreshToken", rotated.get("refreshToken").asText())))).andReturn(), 401);
    }

    private static Map<String, Object> order(UUID supplierTenantId) {
        return Map.of(
                "supplierTenantId", supplierTenantId,
                "orderNumber", "PO-" + UUID.randomUUID().toString().substring(0, 8),
                "orderDate", "2026-12-08",
                "currencyCode", "ZAR",
                "items", List.of(Map.of("lineNumber", 1, "itemCode", "X-1", "description", "Item", "quantity", 1,
                        "unitOfMeasure", "EA", "unitPrice", 10, "taxRate", 15)));
    }
}
