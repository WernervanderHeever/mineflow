package com.mineflow.procurement.infrastructure;

import java.util.Optional;
import java.util.UUID;

import com.mineflow.procurement.domain.PurchaseOrder;
import com.mineflow.procurement.domain.PurchaseOrderStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Every query is tenant-scoped. Suppliers never see orders that are still DRAFT.
 */
public interface PurchaseOrderRepository extends JpaRepository<PurchaseOrder, UUID> {

    Optional<PurchaseOrder> findByIdAndTenantId(UUID id, UUID tenantId);

    Optional<PurchaseOrder> findByIdAndSupplierTenantId(UUID id, UUID supplierTenantId);

    boolean existsByTenantIdAndOrderNumber(UUID tenantId, String orderNumber);

    boolean existsByTenantIdAndOrderNumberAndIdNot(UUID tenantId, String orderNumber, UUID id);

    Optional<PurchaseOrder> findByTenantIdAndSourceSystemAndExternalReference(UUID tenantId, String sourceSystem,
                                                                             String externalReference);

    @Query("""
            select p from PurchaseOrder p
            where p.tenantId = :tenantId
               or (p.supplierTenantId = :tenantId and p.status <> com.mineflow.procurement.domain.PurchaseOrderStatus.DRAFT)
            """)
    Page<PurchaseOrder> findVisible(@Param("tenantId") UUID tenantId, Pageable pageable);

    @Query("""
            select p from PurchaseOrder p
            where (p.tenantId = :tenantId
               or (p.supplierTenantId = :tenantId and p.status <> com.mineflow.procurement.domain.PurchaseOrderStatus.DRAFT))
              and p.status = :status
            """)
    Page<PurchaseOrder> findVisibleByStatus(@Param("tenantId") UUID tenantId,
                                            @Param("status") PurchaseOrderStatus status, Pageable pageable);
}
