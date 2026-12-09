package com.mineflow.identity.application;

import java.util.Set;
import java.util.UUID;

import com.mineflow.audit.application.AuditService;
import com.mineflow.common.exception.ConflictException;
import com.mineflow.common.util.Payloads;
import com.mineflow.identity.domain.Membership;
import com.mineflow.identity.domain.Role;
import com.mineflow.identity.domain.User;
import com.mineflow.identity.infrastructure.MembershipRepository;
import com.mineflow.identity.infrastructure.UserRepository;
import com.mineflow.tenant.application.TenantDirectory;
import com.mineflow.tenant.application.TenantDirectory.TenantSummary;
import com.mineflow.tenant.domain.OrganisationType;
import com.mineflow.tenant.domain.TenantStatus;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Self-service organisation registration. The organisation starts PENDING and cannot be used until a
 * platform administrator approves it.
 */
@Service
public class RegistrationService {

    private final TenantDirectory tenantDirectory;
    private final UserRepository users;
    private final MembershipRepository memberships;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;

    public RegistrationService(TenantDirectory tenantDirectory, UserRepository users, MembershipRepository memberships,
                               PasswordEncoder passwordEncoder, AuditService audit) {
        this.tenantDirectory = tenantDirectory;
        this.users = users;
        this.memberships = memberships;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
    }

    public record RegistrationResult(UUID tenantId, TenantStatus status, UUID userId, Set<Role> roles) {
    }

    @Transactional
    public RegistrationResult register(String organisationName, OrganisationType type, String registrationNumber,
                                       String adminEmail, String adminPassword, String firstName, String lastName) {
        PasswordPolicy.validate(adminPassword);
        String email = User.normaliseEmail(adminEmail);
        if (users.existsByEmail(email)) {
            throw new ConflictException("email-in-use", "An account with this email address already exists.");
        }
        TenantSummary tenant = tenantDirectory.registerOrganisation(organisationName, type, registrationNumber);
        User user = users.save(new User(email, passwordEncoder.encode(adminPassword), firstName.trim(), lastName.trim()));
        Set<Role> roles = Role.founderRoles(type);
        for (Role role : roles) {
            memberships.save(new Membership(tenant.id(), user.getId(), role));
        }
        audit.record(tenant.id(), "User", user.getId(), "CREATED", null,
                Payloads.of("email", email, "roles", roles));
        return new RegistrationResult(tenant.id(), tenant.status(), user.getId(), roles);
    }
}
