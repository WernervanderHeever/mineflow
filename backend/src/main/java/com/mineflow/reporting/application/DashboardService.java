package com.mineflow.reporting.application;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mineflow.common.security.CurrentUser;
import com.mineflow.common.security.SecurityUtils;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Operational dashboard figures. This is a read model that queries across module tables with plain SQL
 * (always tenant-scoped); it never writes and other modules never depend on it.
 */
@Service
public class DashboardService {

    private final JdbcTemplate jdbc;

    public DashboardService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> dashboard() {
        CurrentUser user = SecurityUtils.currentUser();
        UUID tenantId = user.tenantId();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("organisationType", user.organisationType());

        if (user.hasRole("PLATFORM_ADMIN")) {
            result.put("platform", platform());
        }
        String type = user.organisationType() == null ? "" : user.organisationType();
        if (type.equals("MINING_OPERATOR") || type.equals("MINING_CONTRACTOR")) {
            result.put("buyer", buyer(tenantId));
            result.put("warehouse", warehouse(tenantId));
            result.put("finance", finance(tenantId));
        }
        if (type.equals("SUPPLIER") || type.equals("LOGISTICS_PROVIDER") || type.equals("MINING_CONTRACTOR")) {
            result.put("supplier", supplier(tenantId));
        }
        result.put("integrationHealth", countBy(
                "SELECT status AS k, count(*) AS v FROM integrations WHERE tenant_id = ? GROUP BY status", tenantId));
        return result;
    }

    private Map<String, Object> buyer(UUID tenantId) {
        Map<String, Object> buyer = new LinkedHashMap<>();
        buyer.put("purchaseOrdersByStatus", countBy(
                "SELECT status AS k, count(*) AS v FROM purchase_orders WHERE tenant_id = ? GROUP BY status", tenantId));
        buyer.put("awaitingSupplierConfirmation", count(
                "SELECT count(*) FROM purchase_orders WHERE tenant_id = ? AND status = 'SUBMITTED'", tenantId));
        buyer.put("deliveriesInTransit", count(
                "SELECT count(*) FROM deliveries WHERE tenant_id = ? AND status IN ('DISPATCHED','IN_TRANSIT')", tenantId));
        buyer.put("delayedDeliveries", count("""
                SELECT count(*) FROM deliveries WHERE tenant_id = ? AND expected_date < now()
                AND status IN ('PLANNED','DISPATCHED','IN_TRANSIT')""", tenantId));
        buyer.put("supplierPerformance", jdbc.queryForList("""
                SELECT d.supplier_tenant_id AS "supplierTenantId", t.name AS "supplierName",
                       count(*) AS "deliveries",
                       count(*) FILTER (WHERE d.actual_delivery_date > d.expected_date) AS "lateDeliveries",
                       count(*) FILTER (WHERE d.status = 'FAILED') AS "failedDeliveries"
                FROM deliveries d JOIN tenants t ON t.id = d.supplier_tenant_id
                WHERE d.tenant_id = ?
                GROUP BY d.supplier_tenant_id, t.name
                ORDER BY count(*) DESC
                LIMIT 20""", tenantId));
        return buyer;
    }

    private Map<String, Object> warehouse(UUID tenantId) {
        Map<String, Object> warehouse = new LinkedHashMap<>();
        warehouse.put("expectedDeliveries", count(
                "SELECT count(*) FROM deliveries WHERE tenant_id = ? AND status IN ('PLANNED','DISPATCHED','IN_TRANSIT')",
                tenantId));
        warehouse.put("outstandingGoodsReceipts", count("""
                SELECT count(*) FROM purchase_orders WHERE tenant_id = ?
                AND status IN ('ACKNOWLEDGED','PARTIALLY_CONFIRMED','PARTIALLY_RECEIVED')""", tenantId));
        warehouse.put("partialDeliveries", count(
                "SELECT count(*) FROM deliveries WHERE tenant_id = ? AND status = 'PARTIALLY_DELIVERED'", tenantId));
        warehouse.put("rejectedOrDamagedUnits", jdbc.queryForObject("""
                SELECT coalesce(sum(i.quantity_rejected), 0) FROM goods_received_items i
                JOIN goods_received g ON g.id = i.goods_received_id WHERE g.tenant_id = ?""",
                java.math.BigDecimal.class, tenantId));
        warehouse.put("receiptsLast30Days", count(
                "SELECT count(*) FROM goods_received WHERE tenant_id = ? AND received_at > now() - interval '30 days'",
                tenantId));
        return warehouse;
    }

    private Map<String, Object> finance(UUID tenantId) {
        Map<String, Object> finance = new LinkedHashMap<>();
        finance.put("invoicesByStatus", countBy(
                "SELECT status AS k, count(*) AS v FROM invoices WHERE tenant_id = ? GROUP BY status", tenantId));
        finance.put("openDiscrepanciesByType", countBy("""
                SELECT type AS k, count(*) AS v FROM reconciliation_discrepancies
                WHERE tenant_id = ? AND status = 'OPEN' GROUP BY type""", tenantId));
        finance.put("awaitingApproval", count(
                "SELECT count(*) FROM invoices WHERE tenant_id = ? AND status IN ('MATCHED','DISCREPANCY')", tenantId));
        return finance;
    }

    private Map<String, Object> supplier(UUID tenantId) {
        Map<String, Object> supplier = new LinkedHashMap<>();
        supplier.put("newPurchaseOrders", count(
                "SELECT count(*) FROM purchase_orders WHERE supplier_tenant_id = ? AND status = 'SUBMITTED'", tenantId));
        supplier.put("confirmedOrders", count("""
                SELECT count(*) FROM purchase_orders WHERE supplier_tenant_id = ?
                AND status IN ('ACKNOWLEDGED','PARTIALLY_CONFIRMED','PARTIALLY_RECEIVED')""", tenantId));
        supplier.put("expectedDeliveries", count("""
                SELECT count(*) FROM deliveries WHERE supplier_tenant_id = ?
                AND status IN ('PLANNED','DISPATCHED','IN_TRANSIT')""", tenantId));
        supplier.put("completedDeliveries", count(
                "SELECT count(*) FROM deliveries WHERE supplier_tenant_id = ? AND status = 'DELIVERED'", tenantId));
        supplier.put("invoicesByStatus", countBy(
                "SELECT status AS k, count(*) AS v FROM invoices WHERE supplier_tenant_id = ? GROUP BY status", tenantId));
        return supplier;
    }

    private Map<String, Object> platform() {
        Map<String, Object> platform = new LinkedHashMap<>();
        platform.put("organisationsByStatus", countBy("SELECT status AS k, count(*) AS v FROM tenants GROUP BY status"));
        platform.put("outboxByStatus", countBy("SELECT status AS k, count(*) AS v FROM outbox_events GROUP BY status"));
        platform.put("integrationsByStatus", countBy("SELECT status AS k, count(*) AS v FROM integrations GROUP BY status"));
        platform.put("failedIntegrationRunsLast24h", count(
                "SELECT count(*) FROM integration_runs WHERE status = 'FAILED' AND started_at > now() - interval '1 day'"));
        return platform;
    }

    private long count(String sql, Object... args) {
        Long value = jdbc.queryForObject(sql, Long.class, args);
        return value == null ? 0 : value;
    }

    private Map<String, Long> countBy(String sql, Object... args) {
        Map<String, Long> counts = new LinkedHashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList(sql, args);
        for (Map<String, Object> row : rows) {
            counts.put(String.valueOf(row.get("k")), ((Number) row.get("v")).longValue());
        }
        return counts;
    }
}
