package com.mineflow.integration.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import com.mineflow.integration.domain.IntegrationEnums.Capability;
import com.mineflow.integration.domain.IntegrationEnums.Environment;
import com.mineflow.integration.domain.IntegrationEnums.IntegrationStatus;
import com.mineflow.integration.domain.IntegrationEnums.RunStatus;
import com.mineflow.integration.domain.IntegrationEnums.SystemType;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * A configured connection between one organisation and one external system. Non-secret settings are
 * stored in configuration (JSONB); secrets only ever in encryptedCredentials.
 */
@Entity
@Table(name = "integrations")
public class Integration {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "system_type", nullable = false, updatable = false)
    private SystemType systemType;

    @Column(name = "integration_name", nullable = false)
    private String integrationName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Environment environment;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, String> configuration = new HashMap<>();

    @Column(name = "encrypted_credentials")
    private String encryptedCredentials;

    @Column(nullable = false)
    private String capabilities;

    @Column(name = "sync_frequency_minutes")
    private Integer syncFrequencyMinutes;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IntegrationStatus status;

    @Column(name = "last_run_at")
    private Instant lastRunAt;

    @Column(name = "last_run_status")
    private String lastRunStatus;

    @Column(name = "last_success_at")
    private Instant lastSuccessAt;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Integration() {
    }

    public Integration(UUID tenantId, SystemType systemType, String integrationName, Environment environment,
                       Map<String, String> configuration, String encryptedCredentials, Set<Capability> capabilities,
                       Integer syncFrequencyMinutes) {
        this.id = UUID.randomUUID();
        this.tenantId = tenantId;
        this.systemType = systemType;
        this.integrationName = integrationName;
        this.environment = environment;
        this.configuration = new HashMap<>();
        if (configuration != null) {
            configuration.forEach((key, value) -> {
                if (key != null && value != null) {
                    this.configuration.put(key, value);
                }
            });
        }
        this.encryptedCredentials = encryptedCredentials;
        this.capabilities = capabilities.stream().map(Enum::name).sorted().collect(Collectors.joining(","));
        this.syncFrequencyMinutes = syncFrequencyMinutes;
        this.status = IntegrationStatus.ACTIVE;
    }

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
        updatedAt = createdAt;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public void recordRun(RunStatus result, Instant when) {
        lastRunAt = when;
        lastRunStatus = result.name();
        if (result == RunStatus.SUCCEEDED || result == RunStatus.PARTIAL) {
            lastSuccessAt = when;
            if (status == IntegrationStatus.ERROR) {
                status = IntegrationStatus.ACTIVE;
            }
        } else if (result == RunStatus.FAILED && status == IntegrationStatus.ACTIVE) {
            status = IntegrationStatus.ERROR;
        }
    }

    public void disable() {
        status = IntegrationStatus.DISABLED;
    }

    public void enable() {
        status = IntegrationStatus.ACTIVE;
    }

    public boolean isDueForScheduledSync(Instant now) {
        if (syncFrequencyMinutes == null || status == IntegrationStatus.DISABLED) {
            return false;
        }
        return lastRunAt == null || !lastRunAt.plus(Duration.ofMinutes(syncFrequencyMinutes)).isAfter(now);
    }

    public Set<Capability> getCapabilities() {
        if (capabilities == null || capabilities.isBlank()) {
            return EnumSet.noneOf(Capability.class);
        }
        return Arrays.stream(capabilities.split(",")).map(Capability::valueOf)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Capability.class)));
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public SystemType getSystemType() {
        return systemType;
    }

    public String getIntegrationName() {
        return integrationName;
    }

    public Environment getEnvironment() {
        return environment;
    }

    public Map<String, String> getConfiguration() {
        Map<String, String> copy = new HashMap<>();
        if (configuration != null) {
            configuration.forEach((key, value) -> {
                if (key != null && value != null) {
                    copy.put(key, value);
                }
            });
        }
        return copy;
    }

    public String getEncryptedCredentials() {
        return encryptedCredentials;
    }

    public Integer getSyncFrequencyMinutes() {
        return syncFrequencyMinutes;
    }

    public IntegrationStatus getStatus() {
        return status;
    }

    public Instant getLastRunAt() {
        return lastRunAt;
    }

    public String getLastRunStatus() {
        return lastRunStatus;
    }

    public Instant getLastSuccessAt() {
        return lastSuccessAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
