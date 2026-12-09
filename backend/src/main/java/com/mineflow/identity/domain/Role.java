package com.mineflow.identity.domain;

import java.util.EnumSet;
import java.util.Set;

import com.mineflow.tenant.domain.OrganisationType;

public enum Role {
    PLATFORM_ADMIN,
    ORG_ADMIN,
    PROCUREMENT_MANAGER,
    PROCUREMENT_OFFICER,
    SUPPLIER_ADMIN,
    SUPPLIER_OPERATOR,
    WAREHOUSE_MANAGER,
    FINANCE_MANAGER,
    FINANCE_OFFICER,
    AUDITOR;

    /** Roles an organisation administrator may grant, by organisation type. */
    public static Set<Role> assignableFor(OrganisationType type) {
        return switch (type) {
            case MINING_OPERATOR -> EnumSet.of(ORG_ADMIN, PROCUREMENT_MANAGER, PROCUREMENT_OFFICER, WAREHOUSE_MANAGER,
                    FINANCE_MANAGER, FINANCE_OFFICER, AUDITOR);
            case SUPPLIER, LOGISTICS_PROVIDER -> EnumSet.of(SUPPLIER_ADMIN, SUPPLIER_OPERATOR, FINANCE_MANAGER,
                    FINANCE_OFFICER, AUDITOR);
            case MINING_CONTRACTOR -> EnumSet.complementOf(EnumSet.of(PLATFORM_ADMIN));
            case PLATFORM -> EnumSet.of(PLATFORM_ADMIN, AUDITOR);
        };
    }

    /** The role given to the person who registers an organisation. */
    public static Set<Role> founderRoles(OrganisationType type) {
        return switch (type) {
            case SUPPLIER, LOGISTICS_PROVIDER -> EnumSet.of(SUPPLIER_ADMIN);
            case MINING_CONTRACTOR -> EnumSet.of(ORG_ADMIN, SUPPLIER_ADMIN);
            default -> EnumSet.of(ORG_ADMIN);
        };
    }
}
