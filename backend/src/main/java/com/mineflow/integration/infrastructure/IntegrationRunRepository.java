package com.mineflow.integration.infrastructure;

import java.util.UUID;

import com.mineflow.integration.domain.IntegrationRun;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IntegrationRunRepository extends JpaRepository<IntegrationRun, UUID> {

    Page<IntegrationRun> findByIntegrationIdAndTenantId(UUID integrationId, UUID tenantId, Pageable pageable);
}
