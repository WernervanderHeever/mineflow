package com.mineflow.tenant.application;

import java.util.Optional;
import java.util.UUID;

import com.mineflow.audit.application.AuditService;
import com.mineflow.common.events.DomainEventPublisher;
import com.mineflow.common.events.EventTypes;
import com.mineflow.common.exception.BusinessRuleException;
import com.mineflow.common.exception.NotFoundException;
import com.mineflow.common.util.Payloads;
import com.mineflow.tenant.domain.OrganisationType;
import com.mineflow.tenant.domain.RelationshipStatus;
import com.mineflow.tenant.domain.SupplierRelationship;
import com.mineflow.tenant.domain.Tenant;
import com.mineflow.tenant.domain.TenantStatus;
import com.mineflow.tenant.infrastructure.SupplierRelationshipRepository;
import com.mineflow.tenant.infrastructure.TenantRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Public interface of the tenant module used by other modules (identity, procurement, integration).
 * Other modules must not access tenant repositories directly.
 */
@Service
public class TenantDirectory {

    private final TenantRepository tenants;
    private final SupplierRelationshipRepository relationships;
    private final AuditService audit;
    private final DomainEventPublisher events;

    public TenantDirectory(TenantRepository tenants, SupplierRelationshipRepository relationships, AuditService audit,
                           DomainEventPublisher events) {
        this.tenants = tenants;
        this.relationships = relationships;
        this.audit = audit;
        this.events = events;
    }

    public record TenantSummary(UUID id, String name, OrganisationType organisationType, TenantStatus status) {

        public boolean isActive() {
            return status == TenantStatus.ACTIVE;
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public TenantSummary registerOrganisation(String name, OrganisationType type, String registrationNumber) {
        if (type == OrganisationType.PLATFORM) {
            throw new BusinessRuleException("invalid-organisation-type", "Platform organisations cannot be registered.");
        }
        Tenant tenant = tenants.save(new Tenant(name.trim(), type, registrationNumber, TenantStatus.PENDING));
        audit.record(tenant.getId(), "Tenant", tenant.getId(), "REGISTERED", null,
                Payloads.of("name", tenant.getName(), "organisationType", type, "status", tenant.getStatus()));
        events.publish(EventTypes.TENANT_CREATED, tenant.getId(), "Tenant", tenant.getId(),
                Payloads.of("name", tenant.getName(), "organisationType", type.name()));
        return toSummary(tenant);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public TenantSummary ensurePlatformTenant() {
        Tenant platform = tenants.findFirstByOrganisationType(OrganisationType.PLATFORM)
                .orElseGet(() -> tenants.save(
                        new Tenant("MineFlow Platform", OrganisationType.PLATFORM, null, TenantStatus.ACTIVE)));
        return toSummary(platform);
    }

    @Transactional(readOnly = true)
    public TenantSummary get(UUID tenantId) {
        return tenants.findById(tenantId).map(TenantDirectory::toSummary)
                .orElseThrow(() -> new NotFoundException("Organisation", tenantId));
    }

    @Transactional(readOnly = true)
    public Optional<TenantSummary> find(UUID tenantId) {
        return tenants.findById(tenantId).map(TenantDirectory::toSummary);
    }

    /**
     * Throws unless both organisations are active and an ACTIVE relationship exists between them.
     */
    @Transactional(readOnly = true)
    public void requireActiveRelationship(UUID customerTenantId, UUID supplierTenantId) {
        SupplierRelationship relationship = relationships
                .findByCustomerTenantIdAndSupplierTenantId(customerTenantId, supplierTenantId)
                .filter(SupplierRelationship::isActive)
                .orElseThrow(() -> new BusinessRuleException("no-active-relationship",
                        "There is no active supplier relationship between these organisations."));
        boolean bothActive = tenants.findById(relationship.getCustomerTenantId()).map(Tenant::isActive).orElse(false)
                && tenants.findById(relationship.getSupplierTenantId()).map(Tenant::isActive).orElse(false);
        if (!bothActive) {
            throw new BusinessRuleException("organisation-not-active", "Both organisations must be active.");
        }
    }

    /** Resolves the customer's vendor code (as used in their ERP) to a supplier organisation. */
    @Transactional(readOnly = true)
    public Optional<UUID> findActiveSupplierByCode(UUID customerTenantId, String supplierCode) {
        return relationships.findByCustomerTenantIdAndSupplierCodeAndStatus(customerTenantId, supplierCode,
                        RelationshipStatus.ACTIVE)
                .map(SupplierRelationship::getSupplierTenantId);
    }

    static TenantSummary toSummary(Tenant tenant) {
        return new TenantSummary(tenant.getId(), tenant.getName(), tenant.getOrganisationType(), tenant.getStatus());
    }
}
