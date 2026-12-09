package com.mineflow.tenant.application;

import java.util.EnumSet;
import java.util.UUID;

import com.mineflow.audit.application.AuditService;
import com.mineflow.common.events.DomainEventPublisher;
import com.mineflow.common.events.EventTypes;
import com.mineflow.common.exception.ForbiddenOperationException;
import com.mineflow.common.exception.NotFoundException;
import com.mineflow.common.response.PageRequests;
import com.mineflow.common.security.CurrentUser;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.util.Payloads;
import com.mineflow.tenant.domain.OrganisationType;
import com.mineflow.tenant.domain.Tenant;
import com.mineflow.tenant.domain.TenantStatus;
import com.mineflow.tenant.infrastructure.TenantRepository;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantService {

    private final TenantRepository tenants;
    private final AuditService audit;
    private final DomainEventPublisher events;

    public TenantService(TenantRepository tenants, AuditService audit, DomainEventPublisher events) {
        this.tenants = tenants;
        this.audit = audit;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public Tenant get(UUID tenantId) {
        CurrentUser user = SecurityUtils.currentUser();
        if (!user.tenantId().equals(tenantId) && !user.hasRole("PLATFORM_ADMIN")) {
            throw new NotFoundException("Organisation", tenantId);
        }
        return load(tenantId);
    }

    @Transactional
    public Tenant updateProfile(UUID tenantId, String name, String registrationNumber) {
        CurrentUser user = SecurityUtils.currentUser();
        if (!user.tenantId().equals(tenantId)) {
            throw new NotFoundException("Organisation", tenantId);
        }
        if (!user.hasAnyRole("ORG_ADMIN", "SUPPLIER_ADMIN")) {
            throw new ForbiddenOperationException("Only organisation administrators can update the profile.");
        }
        Tenant tenant = load(tenantId);
        var before = Payloads.of("name", tenant.getName(), "registrationNumber", tenant.getRegistrationNumber());
        tenant.updateProfile(name.trim(), registrationNumber);
        audit.record(tenantId, "Tenant", tenantId, "PROFILE_UPDATED", before,
                Payloads.of("name", tenant.getName(), "registrationNumber", tenant.getRegistrationNumber()));
        return tenant;
    }

    // ---- Platform administration -------------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<Tenant> listForPlatform(TenantStatus status, int page, int size) {
        if (status == null) {
            return tenants.findAll(PageRequests.newestFirst(page, size));
        }
        return tenants.findByStatus(status, PageRequests.newestFirst(page, size));
    }

    @Transactional
    public Tenant activate(UUID tenantId) {
        Tenant tenant = load(tenantId);
        TenantStatus previous = tenant.getStatus();
        tenant.activate();
        audit.record(tenantId, "Tenant", tenantId, "ACTIVATED", Payloads.of("status", previous),
                Payloads.of("status", tenant.getStatus()));
        events.publish(EventTypes.TENANT_ACTIVATED, tenantId, "Tenant", tenantId, Payloads.of("name", tenant.getName()));
        return tenant;
    }

    @Transactional
    public Tenant suspend(UUID tenantId) {
        Tenant tenant = load(tenantId);
        if (tenant.getOrganisationType() == OrganisationType.PLATFORM) {
            throw new ForbiddenOperationException("The platform organisation cannot be suspended.");
        }
        TenantStatus previous = tenant.getStatus();
        tenant.suspend();
        audit.record(tenantId, "Tenant", tenantId, "SUSPENDED", Payloads.of("status", previous),
                Payloads.of("status", tenant.getStatus()));
        return tenant;
    }

    // ---- Supplier directory -------------------------------------------------------------------

    @Transactional(readOnly = true)
    public Page<Tenant> listActiveSuppliers(int page, int size) {
        return tenants.findByStatusAndOrganisationTypeIn(TenantStatus.ACTIVE,
                EnumSet.of(OrganisationType.SUPPLIER, OrganisationType.LOGISTICS_PROVIDER,
                        OrganisationType.MINING_CONTRACTOR),
                PageRequests.of(page, size, org.springframework.data.domain.Sort.by("name")));
    }

    @Transactional(readOnly = true)
    public Tenant getActiveSupplier(UUID supplierId) {
        return tenants.findById(supplierId)
                .filter(t -> t.isActive() && t.getOrganisationType().canSupply())
                .orElseThrow(() -> new NotFoundException("Supplier", supplierId));
    }

    private Tenant load(UUID tenantId) {
        return tenants.findById(tenantId).orElseThrow(() -> new NotFoundException("Organisation", tenantId));
    }
}
