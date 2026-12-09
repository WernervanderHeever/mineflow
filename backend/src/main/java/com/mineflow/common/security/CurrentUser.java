package com.mineflow.common.security;

import java.util.Set;
import java.util.UUID;

/**
 * The authenticated principal, derived exclusively from the validated access token.
 * Tenant context is never taken from client-supplied request fields.
 */
public record CurrentUser(UUID userId, UUID tenantId, String organisationType, Set<String> roles, String email) {

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean hasAnyRole(String... candidates) {
        for (String candidate : candidates) {
            if (roles.contains(candidate)) {
                return true;
            }
        }
        return false;
    }
}
