package com.mineflow.identity.infrastructure;

import java.util.List;
import java.util.UUID;

import com.mineflow.identity.domain.AccountStatus;
import com.mineflow.identity.domain.Membership;
import com.mineflow.identity.domain.Role;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MembershipRepository extends JpaRepository<Membership, UUID> {

    List<Membership> findByUserIdAndStatus(UUID userId, AccountStatus status);

    List<Membership> findByTenantIdAndUserId(UUID tenantId, UUID userId);

    List<Membership> findByTenantIdOrderByCreatedAtAsc(UUID tenantId);

    boolean existsByTenantIdAndUserIdAndRole(UUID tenantId, UUID userId, Role role);

    @Query("""
            select distinct u.email from Membership m, User u
            where m.userId = u.id and m.tenantId = :tenantId
              and m.status = com.mineflow.identity.domain.AccountStatus.ACTIVE
              and u.status = com.mineflow.identity.domain.AccountStatus.ACTIVE
            """)
    List<String> findActiveEmailsForTenant(@Param("tenantId") UUID tenantId);
}
