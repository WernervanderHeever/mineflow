package com.mineflow.tenant.infrastructure;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import com.mineflow.tenant.domain.OrganisationType;
import com.mineflow.tenant.domain.Tenant;
import com.mineflow.tenant.domain.TenantStatus;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TenantRepository extends JpaRepository<Tenant, UUID> {

    Page<Tenant> findByStatus(TenantStatus status, Pageable pageable);

    Page<Tenant> findByStatusAndOrganisationTypeIn(TenantStatus status, Collection<OrganisationType> types,
                                                   Pageable pageable);

    Optional<Tenant> findFirstByOrganisationType(OrganisationType type);
}
