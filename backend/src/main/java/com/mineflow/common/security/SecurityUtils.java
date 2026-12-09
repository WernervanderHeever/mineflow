package com.mineflow.common.security;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.mineflow.common.exception.ApiException;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

public final class SecurityUtils {

    public static final String CLAIM_TENANT = "tid";
    public static final String CLAIM_ORG_TYPE = "otype";
    public static final String CLAIM_ROLES = "roles";
    public static final String CLAIM_EMAIL = "email";

    private SecurityUtils() {
    }

    public static Optional<CurrentUser> findCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token) {
            Jwt jwt = token.getToken();
            String tenantId = jwt.getClaimAsString(CLAIM_TENANT);
            if (jwt.getSubject() == null || tenantId == null) {
                return Optional.empty();
            }
            List<String> roles = jwt.getClaimAsStringList(CLAIM_ROLES);
            return Optional.of(new CurrentUser(
                    UUID.fromString(jwt.getSubject()),
                    UUID.fromString(tenantId),
                    jwt.getClaimAsString(CLAIM_ORG_TYPE),
                    roles == null ? Set.of() : Set.copyOf(roles),
                    jwt.getClaimAsString(CLAIM_EMAIL)));
        }
        return Optional.empty();
    }

    public static CurrentUser currentUser() {
        return findCurrentUser().orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "unauthenticated",
                "Authentication required", "A valid access token is required."));
    }
}
