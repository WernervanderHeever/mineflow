package com.mineflow.tenant.domain;

import java.time.Instant;
import java.util.UUID;

import com.mineflow.common.exception.InvalidStateTransitionException;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

/**
 * A participating organisation. Every business record is owned by exactly one tenant.
 */
@Entity
@Table(name = "tenants")
public class Tenant {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "organisation_type", nullable = false)
    private OrganisationType organisationType;

    @Column(name = "registration_number")
    private String registrationNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TenantStatus status;

    @Version
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Tenant() {
    }

    public Tenant(String name, OrganisationType organisationType, String registrationNumber, TenantStatus status) {
        this.id = UUID.randomUUID();
        this.name = name;
        this.organisationType = organisationType;
        this.registrationNumber = registrationNumber;
        this.status = status;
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

    public void updateProfile(String name, String registrationNumber) {
        this.name = name;
        this.registrationNumber = registrationNumber;
    }

    public void activate() {
        if (status != TenantStatus.PENDING && status != TenantStatus.SUSPENDED) {
            throw new InvalidStateTransitionException("Organisation", status, TenantStatus.ACTIVE);
        }
        status = TenantStatus.ACTIVE;
    }

    public void suspend() {
        if (status != TenantStatus.ACTIVE && status != TenantStatus.PENDING) {
            throw new InvalidStateTransitionException("Organisation", status, TenantStatus.SUSPENDED);
        }
        status = TenantStatus.SUSPENDED;
    }

    public boolean isActive() {
        return status == TenantStatus.ACTIVE;
    }

    public UUID getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public OrganisationType getOrganisationType() {
        return organisationType;
    }

    public String getRegistrationNumber() {
        return registrationNumber;
    }

    public TenantStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
