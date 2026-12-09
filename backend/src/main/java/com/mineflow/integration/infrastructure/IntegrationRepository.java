package com.mineflow.integration.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mineflow.integration.domain.Integration;
import com.mineflow.integration.domain.IntegrationEnums.IntegrationStatus;

import org.springframework.data.jpa.repository.JpaRepository;

public interface IntegrationRepository extends JpaRepository<Integration, UUID> {

    List<Integration> findByTenantIdOrderByCreatedAtAsc(UUID tenantId);

    Optional<Integration> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByTenantIdAndIntegrationName(UUID tenantId, String integrationName);

    List<Integration> findByStatusNotAndSyncFrequencyMinutesNotNull(IntegrationStatus status);
}
