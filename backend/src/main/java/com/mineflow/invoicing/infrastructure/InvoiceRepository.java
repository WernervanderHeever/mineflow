package com.mineflow.invoicing.infrastructure;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.mineflow.invoicing.domain.Invoice;
import com.mineflow.invoicing.domain.InvoiceStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    boolean existsByTenantIdAndSupplierTenantIdAndInvoiceNumber(UUID tenantId, UUID supplierTenantId,
                                                                String invoiceNumber);

    @Query("select i from Invoice i where i.tenantId = :tenantId or i.supplierTenantId = :tenantId")
    Page<Invoice> findVisible(@Param("tenantId") UUID tenantId, Pageable pageable);

    @Query("""
            select i from Invoice i
            where (i.tenantId = :tenantId or i.supplierTenantId = :tenantId) and i.status = :status
            """)
    Page<Invoice> findVisibleByStatus(@Param("tenantId") UUID tenantId, @Param("status") InvoiceStatus status,
                                      Pageable pageable);

    @Query("""
            select i from Invoice i
            where (i.tenantId = :tenantId or i.supplierTenantId = :tenantId) and i.purchaseOrderId = :purchaseOrderId
            """)
    Page<Invoice> findVisibleForOrder(@Param("tenantId") UUID tenantId, @Param("purchaseOrderId") UUID purchaseOrderId,
                                      Pageable pageable);

    List<Invoice> findByTenantIdAndStatusOrderByCreatedAtAsc(UUID tenantId, InvoiceStatus status);

    /** Quantities billed per order line on other, non-rejected invoices for the same order. */
    @Query("""
            select it.purchaseOrderItemId, sum(it.quantity) from InvoiceItem it join it.invoice inv
            where inv.purchaseOrderId = :purchaseOrderId and inv.id <> :excludeInvoiceId
              and inv.status not in :excludedStatuses and it.purchaseOrderItemId is not null
            group by it.purchaseOrderItemId
            """)
    List<Object[]> sumInvoicedQuantities(@Param("purchaseOrderId") UUID purchaseOrderId,
                                         @Param("excludeInvoiceId") UUID excludeInvoiceId,
                                         @Param("excludedStatuses") Collection<InvoiceStatus> excludedStatuses);

    /** Another live invoice from the same supplier with the same date and total: a likely duplicate. */
    @Query("""
            select count(i) from Invoice i
            where i.tenantId = :tenantId and i.supplierTenantId = :supplierTenantId and i.id <> :invoiceId
              and i.invoiceDate = :invoiceDate and i.totalAmount = :totalAmount
              and i.status <> com.mineflow.invoicing.domain.InvoiceStatus.REJECTED
            """)
    long countPossibleDuplicates(@Param("tenantId") UUID tenantId, @Param("supplierTenantId") UUID supplierTenantId,
                                    @Param("invoiceId") UUID invoiceId, @Param("invoiceDate") LocalDate invoiceDate,
                                    @Param("totalAmount") BigDecimal totalAmount);
}
