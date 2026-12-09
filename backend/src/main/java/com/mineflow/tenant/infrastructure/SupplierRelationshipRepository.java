package com.mineflow.tenant.infrastructure;

import java.util.Optional;
import java.util.UUID;

import com.mineflow.tenant.domain.RelationshipStatus;
import com.mineflow.tenant.domain.SupplierRelationship;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupplierRelationshipRepository extends JpaRepository<SupplierRelationship, UUID> {

    Optional<SupplierRelationship> findByCustomerTenantIdAndSupplierTenantId(UUID customerTenantId,
                                                                             UUID supplierTenantId);

    Optional<SupplierRelationship> findByCustomerTenantIdAndSupplierCodeAndStatus(UUID customerTenantId,
                                                                                 String supplierCode,
                                                                                 RelationshipStatus status);

    boolean existsByCustomerTenantIdAndSupplierCode(UUID customerTenantId, String supplierCode);

    @Query("""
            select r from SupplierRelationship r
            where r.customerTenantId = :tenantId or r.supplierTenantId = :tenantId
            """)
    Page<SupplierRelationship> findInvolving(@Param("tenantId") UUID tenantId, Pageable pageable);
}
