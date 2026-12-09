package com.mineflow.tenant.domain;

public enum OrganisationType {
    MINING_OPERATOR,
    SUPPLIER,
    LOGISTICS_PROVIDER,
    MINING_CONTRACTOR,
    PLATFORM;

    /** Organisations that issue purchase orders. */
    public boolean canBuy() {
        return this == MINING_OPERATOR || this == MINING_CONTRACTOR;
    }

    /** Organisations that fulfil purchase orders. */
    public boolean canSupply() {
        return this == SUPPLIER || this == LOGISTICS_PROVIDER || this == MINING_CONTRACTOR;
    }
}
