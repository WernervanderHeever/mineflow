package com.mineflow.integration.domain;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * Maps an identifier in an external system to the MineFlow record it produced.
 */
@Entity
@Table(name = "external_id_mappings")
public class ExternalIdMapping {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "integration_id", nullable = false, updatable = false)
    private UUID integrationId;

    @Column(name = "entity_type", nullable = false, updatable = false)
    private String entityType;

    @Column(name = "external_id", nullable = false, updatable = false)
    private String externalId;

    @Column(name = "internal_id", nullable = false, updatable = false)
    private UUID internalId;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ExternalIdMapping() {
    }

    public ExternalIdMapping(UUID tenantId, UUID integrationId, String entityType, String externalId, UUID internalId) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.integrationId = integrationId;
        this.entityType = entityType;
        this.externalId = externalId;
        this.internalId = internalId;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public UUID getInternalId() {
        return internalId;
    }

    public String getExternalId() {
        return externalId;
    }
}
