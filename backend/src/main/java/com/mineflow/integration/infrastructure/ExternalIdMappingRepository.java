package com.mineflow.integration.infrastructure;

import java.util.Optional;
import java.util.UUID;

import com.mineflow.integration.domain.ExternalIdMapping;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ExternalIdMappingRepository extends JpaRepository<ExternalIdMapping, UUID> {

    Optional<ExternalIdMapping> findByIntegrationIdAndEntityTypeAndExternalId(UUID integrationId, String entityType,
                                                                              String externalId);
}
