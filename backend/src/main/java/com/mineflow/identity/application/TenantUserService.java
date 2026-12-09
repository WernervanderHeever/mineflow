package com.mineflow.identity.application;

import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mineflow.audit.application.AuditService;
import com.mineflow.common.exception.BadRequestException;
import com.mineflow.common.exception.BusinessRuleException;
import com.mineflow.common.exception.ForbiddenOperationException;
import com.mineflow.common.exception.NotFoundException;
import com.mineflow.common.security.CurrentUser;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.util.Payloads;
import com.mineflow.identity.domain.AccountStatus;
import com.mineflow.identity.domain.Membership;
import com.mineflow.identity.domain.Role;
import com.mineflow.identity.domain.User;
import com.mineflow.identity.infrastructure.MembershipRepository;
import com.mineflow.identity.infrastructure.RefreshTokenRepository;
import com.mineflow.identity.infrastructure.UserRepository;
import com.mineflow.tenant.application.TenantDirectory;
import com.mineflow.tenant.application.TenantDirectory.TenantSummary;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TenantUserService {

    private final UserRepository users;
    private final MembershipRepository memberships;
    private final RefreshTokenRepository refreshTokens;
    private final TenantDirectory tenantDirectory;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;

    public TenantUserService(UserRepository users, MembershipRepository memberships, RefreshTokenRepository refreshTokens,
                             TenantDirectory tenantDirectory, PasswordEncoder passwordEncoder, AuditService audit) {
        this.users = users;
        this.memberships = memberships;
        this.refreshTokens = refreshTokens;
        this.tenantDirectory = tenantDirectory;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
    }

    public record TenantUserView(UUID userId, String email, String firstName, String lastName,
                                 AccountStatus accountStatus, Set<Role> roles, Set<Role> suspendedRoles) {
    }

    @Transactional(readOnly = true)
    public List<TenantUserView> list(UUID tenantId) {
        requireAdminOf(tenantId);
        Map<UUID, List<Membership>> byUser = new LinkedHashMap<>();
        for (Membership membership : memberships.findByTenantIdOrderByCreatedAtAsc(tenantId)) {
            byUser.computeIfAbsent(membership.getUserId(), id -> new java.util.ArrayList<>()).add(membership);
        }
        Map<UUID, User> usersById = new LinkedHashMap<>();
        users.findAllById(byUser.keySet()).forEach(user -> usersById.put(user.getId(), user));
        return byUser.entrySet().stream()
                .filter(entry -> usersById.containsKey(entry.getKey()))
                .map(entry -> toView(usersById.get(entry.getKey()), entry.getValue()))
                .toList();
    }

    @Transactional
    public TenantUserView addUser(UUID tenantId, String email, String password, String firstName, String lastName,
                                  Set<Role> roles) {
        requireAdminOf(tenantId);
        TenantSummary tenant = tenantDirectory.get(tenantId);
        if (roles == null || roles.isEmpty()) {
            throw new BadRequestException("roles-required", "At least one role is required.");
        }
        Set<Role> assignable = Role.assignableFor(tenant.organisationType());
        for (Role role : roles) {
            if (!assignable.contains(role)) {
                throw new BusinessRuleException("role-not-assignable",
                        "Role " + role + " cannot be assigned in a " + tenant.organisationType() + " organisation.");
            }
        }

        String normalisedEmail = User.normaliseEmail(email);
        User user = users.findByEmail(normalisedEmail).orElse(null);
        boolean created = false;
        if (user == null) {
            PasswordPolicy.validate(password);
            if (firstName == null || firstName.isBlank() || lastName == null || lastName.isBlank()) {
                throw new BadRequestException("name-required", "First and last name are required for new users.");
            }
            user = users.save(new User(normalisedEmail, passwordEncoder.encode(password), firstName.trim(),
                    lastName.trim()));
            created = true;
        }
        List<Membership> existing = memberships.findByTenantIdAndUserId(tenantId, user.getId());
        for (Role role : roles) {
            Membership match = existing.stream().filter(m -> m.getRole() == role).findFirst().orElse(null);
            if (match == null) {
                memberships.save(new Membership(tenantId, user.getId(), role));
            } else {
                match.reactivate();
            }
        }
        audit.record(tenantId, "Membership", user.getId(), created ? "USER_CREATED" : "ROLES_GRANTED", null,
                Payloads.of("email", normalisedEmail, "roles", roles));
        return toView(user, memberships.findByTenantIdAndUserId(tenantId, user.getId()));
    }

    @Transactional
    public TenantUserView suspendUser(UUID tenantId, UUID userId) {
        CurrentUser current = requireAdminOf(tenantId);
        if (current.userId().equals(userId)) {
            throw new BusinessRuleException("cannot-suspend-self", "Administrators cannot suspend themselves.");
        }
        List<Membership> userMemberships = memberships.findByTenantIdAndUserId(tenantId, userId);
        if (userMemberships.isEmpty()) {
            throw new NotFoundException("User", userId);
        }
        userMemberships.forEach(Membership::suspend);
        refreshTokens.revokeAllForUserInTenant(userId, tenantId, Instant.now());
        audit.record(tenantId, "Membership", userId, "SUSPENDED", null, Payloads.of("userId", userId));
        User user = users.findById(userId).orElseThrow(() -> new NotFoundException("User", userId));
        return toView(user, userMemberships);
    }

    private CurrentUser requireAdminOf(UUID tenantId) {
        CurrentUser current = SecurityUtils.currentUser();
        if (!current.tenantId().equals(tenantId)) {
            throw new NotFoundException("Organisation", tenantId);
        }
        if (!current.hasAnyRole("ORG_ADMIN", "SUPPLIER_ADMIN", "PLATFORM_ADMIN")) {
            throw new ForbiddenOperationException("Only organisation administrators can manage users.");
        }
        return current;
    }

    private static TenantUserView toView(User user, List<Membership> userMemberships) {
        Set<Role> active = EnumSet.noneOf(Role.class);
        Set<Role> suspended = EnumSet.noneOf(Role.class);
        for (Membership membership : userMemberships) {
            (membership.isActive() ? active : suspended).add(membership.getRole());
        }
        return new TenantUserView(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(),
                user.getStatus(), active, suspended);
    }
}
