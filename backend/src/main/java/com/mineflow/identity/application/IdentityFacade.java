package com.mineflow.identity.application;

import java.util.List;
import java.util.UUID;

import com.mineflow.identity.infrastructure.MembershipRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Public interface of the identity module for other modules (e.g. notifications).
 */
@Service
public class IdentityFacade {

    private final MembershipRepository memberships;

    public IdentityFacade(MembershipRepository memberships) {
        this.memberships = memberships;
    }

    @Transactional(readOnly = true)
    public List<String> activeUserEmails(UUID tenantId) {
        return memberships.findActiveEmailsForTenant(tenantId);
    }
}
