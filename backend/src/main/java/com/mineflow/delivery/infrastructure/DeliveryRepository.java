package com.mineflow.delivery.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.mineflow.delivery.domain.Delivery;
import com.mineflow.delivery.domain.DeliveryStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DeliveryRepository extends JpaRepository<Delivery, UUID> {

    boolean existsBySupplierTenantIdAndDeliveryReference(UUID supplierTenantId, String deliveryReference);

    @Query("select d from Delivery d where d.tenantId = :tenantId or d.supplierTenantId = :tenantId")
    Page<Delivery> findVisible(@Param("tenantId") UUID tenantId, Pageable pageable);

    @Query("""
            select d from Delivery d
            where (d.tenantId = :tenantId or d.supplierTenantId = :tenantId) and d.purchaseOrderId = :purchaseOrderId
            """)
    Page<Delivery> findVisibleForOrder(@Param("tenantId") UUID tenantId, @Param("purchaseOrderId") UUID purchaseOrderId,
                                       Pageable pageable);

    /** Total quantity shipped per purchase-order line across deliveries that are not cancelled/failed. */
    @Query("""
            select i.purchaseOrderItemId, sum(i.quantity) from DeliveryItem i join i.delivery d
            where d.purchaseOrderId = :purchaseOrderId and d.status not in :excluded
            group by i.purchaseOrderItemId
            """)
    List<Object[]> sumShippedByLine(@Param("purchaseOrderId") UUID purchaseOrderId,
                                    @Param("excluded") Collection<DeliveryStatus> excluded);
}
