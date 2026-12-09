package com.mineflow.reconciliation.infrastructure;

import java.util.UUID;

import com.mineflow.reconciliation.domain.DiscrepancyStatus;
import com.mineflow.reconciliation.domain.ReconciliationDiscrepancy;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DiscrepancyRepository extends JpaRepository<ReconciliationDiscrepancy, UUID> {

    Page<ReconciliationDiscrepancy> findByTenantIdAndStatus(UUID tenantId, DiscrepancyStatus status, Pageable pageable);
}
