package com.mineflow.delivery.domain;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

public enum DeliveryStatus {
    PLANNED,
    DISPATCHED,
    IN_TRANSIT,
    DELIVERED,
    PARTIALLY_DELIVERED,
    FAILED,
    CANCELLED;

    private static final Map<DeliveryStatus, Set<DeliveryStatus>> ALLOWED = new EnumMap<>(DeliveryStatus.class);

    static {
        // PLANNED -> DELIVERED covers goods received at the gate before the supplier marked dispatch.
        ALLOWED.put(PLANNED, EnumSet.of(DISPATCHED, DELIVERED, CANCELLED));
        ALLOWED.put(DISPATCHED, EnumSet.of(IN_TRANSIT, DELIVERED, PARTIALLY_DELIVERED, FAILED));
        ALLOWED.put(IN_TRANSIT, EnumSet.of(DELIVERED, PARTIALLY_DELIVERED, FAILED));
        ALLOWED.put(PARTIALLY_DELIVERED, EnumSet.of(DELIVERED));
        ALLOWED.put(DELIVERED, EnumSet.noneOf(DeliveryStatus.class));
        ALLOWED.put(FAILED, EnumSet.noneOf(DeliveryStatus.class));
        ALLOWED.put(CANCELLED, EnumSet.noneOf(DeliveryStatus.class));
    }

    public boolean canTransitionTo(DeliveryStatus target) {
        return ALLOWED.get(this).contains(target);
    }

    /** Deliveries in these states do not count towards shipped quantities. */
    public boolean isVoid() {
        return this == FAILED || this == CANCELLED;
    }

    public boolean hasArrived() {
        return this == DELIVERED || this == PARTIALLY_DELIVERED;
    }
}
