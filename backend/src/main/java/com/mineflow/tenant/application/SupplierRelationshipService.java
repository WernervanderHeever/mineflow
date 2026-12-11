package com.mineflow.tenant.application;

import java.util.List;
import java.util.UUID;

import com.mineflow.audit.application.AuditService;
import com.mineflow.common.events.DomainEventPublisher;
import com.mineflow.common.events.EventTypes;
import com.mineflow.common.exception.BusinessRuleException;
import com.mineflow.common.exception.ConflictException;
import com.mineflow.common.exception.ForbiddenOperationException;
import com.mineflow.common.exception.NotFoundException;
import com.mineflow.common.response.PageRequests;
import com.mineflow.common.security.CurrentUser;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.util.Payloads;
import com.mineflow.tenant.domain.RelationshipStatus;
import com.mineflow.tenant.domain.SupplierRelationship;
import com.mineflow.tenant.domain.Tenant;
import com.mineflow.tenant.infrastructure.SupplierRelationshipRepository;
import com.mineflow.tenant.infrastructure.TenantRepository;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Customer organisations invite suppliers; the supplier accepts. Only ACTIVE relationships permit
 * purchase orders and other cross-organisation data exchange.
 */
@Service
public class SupplierRelationshipService {

    private final SupplierRelationshipRepository relationships;
    private final TenantRepository tenants;
    private final AuditService audit;
    private final DomainEventPublisher events;

    public SupplierRelationshipService(SupplierRelationshipRepository relationships, TenantRepository tenants,
                                       AuditService audit, DomainEventPublisher events) {
        this.relationships = relationships;
        this.tenants = tenants;
        this.audit = audit;
        this.events = events;
    }

    @Transactional
    public SupplierRelationship create(UUID supplierTenantId, String supplierCode) {
        CurrentUser user = SecurityUtils.currentUser();
        Tenant customer = tenants.findById(user.tenantId())
                .orElseThrow(() -> new NotFoundException("Organisation", user.tenantId()));
        if (!customer.getOrganisationType().canBuy()) {
            throw new BusinessRuleException("organisation-cannot-buy",
                    "Only mining operators and contractors can create supplier relationships.");
        }
        if (customer.getId().equals(supplierTenantId)) {
            throw new BusinessRuleException("self-relationship", "An organisation cannot supply itself.");
        }
        Tenant supplier = tenants.findById(supplierTenantId)
                .filter(t -> t.isActive() && t.getOrganisationType().canSupply())
                .orElseThrow(() -> new NotFoundException("Supplier", supplierTenantId));
        if (relationships.findByCustomerTenantIdAndSupplierTenantId(customer.getId(), supplier.getId()).isPresent()) {
            throw new ConflictException("relationship-exists", "A relationship with this supplier already exists.");
        }
        String code = supplierCode == null || supplierCode.isBlank() ? null : supplierCode.trim();
        if (code != null && relationships.existsByCustomerTenantIdAndSupplierCode(customer.getId(), code)) {
            throw new ConflictException("supplier-code-in-use", "Supplier code " + code + " is already assigned.");
        }

        SupplierRelationship relationship = relationships.save(
                new SupplierRelationship(customer.getId(), supplier.getId(), code));
        audit.record(customer.getId(), "SupplierRelationship", relationship.getId(), "CREATED", null,
                Payloads.of("supplierTenantId", supplier.getId(), "supplierCode", code, "status", relationship.getStatus()));
        events.publish(EventTypes.SUPPLIER_RELATIONSHIP_CREATED, customer.getId(), "SupplierRelationship",
                relationship.getId(), Payloads.of(
                        "customerTenantId", customer.getId().toString(),
                        "customerName", customer.getName(),
                        "supplierTenantId", supplier.getId().toString(),
                        EventTypes.RECIPIENTS, List.of(supplier.getId().toString())));
        return relationship;
    }

    @Transactional
    public SupplierRelationship accept(UUID relationshipId) {
        CurrentUser user = SecurityUtils.currentUser();
        SupplierRelationship relationship = loadInvolving(relationshipId, user.tenantId());
        if (!relationship.getSupplierTenantId().equals(user.tenantId())) {
            throw new ForbiddenOperationException("Only the supplier organisation can accept a relationship.");
        }
        RelationshipStatus previous = relationship.getStatus();
        relationship.accept();
        audit.record(relationship.getCustomerTenantId(), "SupplierRelationship", relationship.getId(), "ACCEPTED",
                Payloads.of("status", previous), Payloads.of("status", relationship.getStatus()));
        events.publish(EventTypes.SUPPLIER_RELATIONSHIP_ACTIVATED, relationship.getCustomerTenantId(),
                "SupplierRelationship", relationship.getId(), Payloads.of(
                        "supplierTenantId", relationship.getSupplierTenantId().toString(),
                        EventTypes.RECIPIENTS, List.of(relationship.getCustomerTenantId().toString())));
        return relationship;
    }

    @Transactional
    public SupplierRelationship suspend(UUID relationshipId) {
        CurrentUser user = SecurityUtils.currentUser();
        SupplierRelationship relationship = loadInvolving(relationshipId, user.tenantId());
        RelationshipStatus previous = relationship.getStatus();
        relationship.suspend();
        audit.record(relationship.getCustomerTenantId(), "SupplierRelationship", relationship.getId(), "SUSPENDED",
                Payloads.of("status", previous), Payloads.of("status", relationship.getStatus()));
        return relationship;
    }

    @Transactional(readOnly = true)
    public Page<SupplierRelationship> list(int page, int size) {
        return relationships.findInvolving(SecurityUtils.currentUser().tenantId(), PageRequests.newestFirst(page, size));
    }

    @Transactional(readOnly = true)
    public SupplierRelationship get(UUID relationshipId) {
        return loadInvolving(relationshipId, SecurityUtils.currentUser().tenantId());
    }

    /** Display names of the organisations on the given relationships (both parties may see each other's name). */
    @Transactional(readOnly = true)
    public java.util.Map<UUID, String> organisationNames(java.util.Collection<SupplierRelationship> items) {
        java.util.Set<UUID> ids = new java.util.HashSet<>();
        for (SupplierRelationship relationship : items) {
            ids.add(relationship.getCustomerTenantId());
            ids.add(relationship.getSupplierTenantId());
        }
        java.util.Map<UUID, String> names = new java.util.HashMap<>();
        tenants.findAllById(ids).forEach(tenant -> names.put(tenant.getId(), tenant.getName()));
        return names;
    }

    private SupplierRelationship loadInvolving(UUID relationshipId, UUID tenantId) {
        return relationships.findById(relationshipId)
                .filter(r -> r.getCustomerTenantId().equals(tenantId) || r.getSupplierTenantId().equals(tenantId))
                .orElseThrow(() -> new NotFoundException("Supplier relationship", relationshipId));
    }
}
