package com.mineflow.identity.application;

import java.time.Instant;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mineflow.audit.application.AuditService;
import com.mineflow.common.exception.ApiException;
import com.mineflow.common.exception.BadRequestException;
import com.mineflow.common.exception.NotFoundException;
import com.mineflow.common.security.CurrentUser;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.util.Hashing;
import com.mineflow.common.util.Payloads;
import com.mineflow.identity.application.TokenService.AuthTokens;
import com.mineflow.identity.domain.AccountStatus;
import com.mineflow.identity.domain.Membership;
import com.mineflow.identity.domain.RefreshToken;
import com.mineflow.identity.domain.Role;
import com.mineflow.identity.domain.User;
import com.mineflow.identity.infrastructure.MembershipRepository;
import com.mineflow.identity.infrastructure.RefreshTokenRepository;
import com.mineflow.identity.infrastructure.UserRepository;
import com.mineflow.tenant.application.TenantDirectory;
import com.mineflow.tenant.application.TenantDirectory.TenantSummary;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserRepository users;
    private final MembershipRepository memberships;
    private final RefreshTokenRepository refreshTokens;
    private final TenantDirectory tenantDirectory;
    private final TokenService tokenService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService audit;
    private final String timingDummyHash;

    public AuthService(UserRepository users, MembershipRepository memberships, RefreshTokenRepository refreshTokens,
                       TenantDirectory tenantDirectory, TokenService tokenService, PasswordEncoder passwordEncoder,
                       AuditService audit) {
        this.users = users;
        this.memberships = memberships;
        this.refreshTokens = refreshTokens;
        this.tenantDirectory = tenantDirectory;
        this.tokenService = tokenService;
        this.passwordEncoder = passwordEncoder;
        this.audit = audit;
        this.timingDummyHash = passwordEncoder.encode("timing-equaliser-" + UUID.randomUUID());
    }

    public record MeView(UUID userId, String email, String firstName, String lastName, TenantSummary organisation,
                         Set<String> roles) {
    }

    @Transactional
    public AuthTokens login(String email, String password, UUID requestedTenantId) {
        Optional<User> found = users.findByEmail(User.normaliseEmail(email));
        if (found.isEmpty()) {
            // Equalise response time so that account existence cannot be inferred.
            passwordEncoder.matches(password, timingDummyHash);
            throw invalidCredentials();
        }
        User user = found.get();
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            log.info("Failed login for user {}", user.getId());
            throw invalidCredentials();
        }
        if (!user.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "account-suspended", "Account suspended",
                    "This account has been suspended.");
        }

        Map<UUID, Set<Role>> rolesByTenant = activeRolesByTenant(user.getId());
        if (rolesByTenant.isEmpty()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "no-active-membership", "No organisation access",
                    "This account does not belong to an active organisation.");
        }
        UUID tenantId;
        if (requestedTenantId != null) {
            if (!rolesByTenant.containsKey(requestedTenantId)) {
                throw invalidCredentials();
            }
            tenantId = requestedTenantId;
        } else if (rolesByTenant.size() == 1) {
            tenantId = rolesByTenant.keySet().iterator().next();
        } else {
            throw new BadRequestException("organisation-selection-required",
                    "This account belongs to several organisations. Supply tenantId, one of: " + rolesByTenant.keySet());
        }

        TenantSummary tenant = requireActiveTenant(tenantId);
        AuthTokens tokens = tokenService.issue(user, tenant, rolesByTenant.get(tenantId));
        audit.record(tenantId, "User", user.getId(), "LOGIN", null, Payloads.of("userId", user.getId()));
        return tokens;
    }

    /**
     * Rotates the refresh token. Presenting an already-revoked token (possible theft) revokes every
     * refresh token of that user; that revocation is committed even though the request fails.
     */
    @Transactional(noRollbackFor = ApiException.class)
    public AuthTokens refresh(String rawRefreshToken) {
        Instant now = Instant.now();
        RefreshToken token = refreshTokens.findByTokenHash(Hashing.sha256Hex(rawRefreshToken))
                .orElseThrow(AuthService::invalidRefreshToken);
        if (token.isRevoked()) {
            int revoked = refreshTokens.revokeAllForUser(token.getUserId(), now);
            log.warn("Refresh token re-use detected for user {}; revoked {} tokens", token.getUserId(), revoked);
            throw invalidRefreshToken();
        }
        if (!token.isUsable(now)) {
            throw invalidRefreshToken();
        }
        token.revoke(now);

        User user = users.findById(token.getUserId()).filter(User::isActive).orElseThrow(AuthService::invalidRefreshToken);
        Set<Role> roles = activeRolesByTenant(user.getId()).get(token.getTenantId());
        if (roles == null || roles.isEmpty()) {
            throw invalidRefreshToken();
        }
        TenantSummary tenant = requireActiveTenant(token.getTenantId());
        return tokenService.issue(user, tenant, roles);
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        refreshTokens.findByTokenHash(Hashing.sha256Hex(rawRefreshToken))
                .ifPresent(token -> token.revoke(Instant.now()));
    }

    @Transactional(readOnly = true)
    public MeView me() {
        CurrentUser current = SecurityUtils.currentUser();
        User user = users.findById(current.userId()).orElseThrow(() -> new NotFoundException("User", current.userId()));
        return new MeView(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(),
                tenantDirectory.get(current.tenantId()), current.roles());
    }

    private Map<UUID, Set<Role>> activeRolesByTenant(UUID userId) {
        List<Membership> active = memberships.findByUserIdAndStatus(userId, AccountStatus.ACTIVE);
        Map<UUID, Set<Role>> result = new LinkedHashMap<>();
        for (Membership membership : active) {
            result.computeIfAbsent(membership.getTenantId(), id -> EnumSet.noneOf(Role.class)).add(membership.getRole());
        }
        return result;
    }

    private TenantSummary requireActiveTenant(UUID tenantId) {
        TenantSummary tenant = tenantDirectory.get(tenantId);
        if (!tenant.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "organisation-not-active", "Organisation not active",
                    "The organisation is " + tenant.status() + ". Access is available once it has been approved.");
        }
        return tenant;
    }

    private static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "invalid-credentials", "Invalid credentials",
                "The email address or password is incorrect.");
    }

    private static ApiException invalidRefreshToken() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "invalid-refresh-token", "Invalid refresh token",
                "The refresh token is invalid, expired or has been revoked.");
    }
}
