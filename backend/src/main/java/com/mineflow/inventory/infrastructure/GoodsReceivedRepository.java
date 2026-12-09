package com.mineflow.inventory.infrastructure;

import java.util.List;
import java.util.UUID;

import com.mineflow.inventory.domain.GoodsReceived;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GoodsReceivedRepository extends JpaRepository<GoodsReceived, UUID> {

    boolean existsByTenantIdAndReceiptReference(UUID tenantId, String receiptReference);

    @Query("select g from GoodsReceived g where g.tenantId = :tenantId or g.supplierTenantId = :tenantId")
    Page<GoodsReceived> findVisible(@Param("tenantId") UUID tenantId, Pageable pageable);

    @Query("""
            select g from GoodsReceived g
            where (g.tenantId = :tenantId or g.supplierTenantId = :tenantId) and g.purchaseOrderId = :purchaseOrderId
            """)
    Page<GoodsReceived> findVisibleForOrder(@Param("tenantId") UUID tenantId,
                                            @Param("purchaseOrderId") UUID purchaseOrderId, Pageable pageable);

    /** Quantity (accepted + rejected) already received per order line against one delivery. */
    @Query("""
            select i.purchaseOrderItemId, sum(i.quantityReceived + i.quantityRejected)
            from GoodsReceivedItem i join i.goodsReceived g
            where g.deliveryId = :deliveryId
            group by i.purchaseOrderItemId
            """)
    List<Object[]> sumReceivedForDelivery(@Param("deliveryId") UUID deliveryId);
}
