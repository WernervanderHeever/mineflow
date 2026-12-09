package com.mineflow.procurement.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class PurchaseOrderStatusTest {

    @Test
    void happyPathTransitionsAreAllowed() {
        assertThat(PurchaseOrderStatus.DRAFT.canTransitionTo(PurchaseOrderStatus.SUBMITTED)).isTrue();
        assertThat(PurchaseOrderStatus.SUBMITTED.canTransitionTo(PurchaseOrderStatus.ACKNOWLEDGED)).isTrue();
        assertThat(PurchaseOrderStatus.ACKNOWLEDGED.canTransitionTo(PurchaseOrderStatus.PARTIALLY_RECEIVED)).isTrue();
        assertThat(PurchaseOrderStatus.PARTIALLY_RECEIVED.canTransitionTo(PurchaseOrderStatus.FULLY_RECEIVED)).isTrue();
        assertThat(PurchaseOrderStatus.FULLY_RECEIVED.canTransitionTo(PurchaseOrderStatus.CLOSED)).isTrue();
    }

    @Test
    void arbitraryJumpsAreRejected() {
        assertThat(PurchaseOrderStatus.DRAFT.canTransitionTo(PurchaseOrderStatus.ACKNOWLEDGED)).isFalse();
        assertThat(PurchaseOrderStatus.DRAFT.canTransitionTo(PurchaseOrderStatus.FULLY_RECEIVED)).isFalse();
        assertThat(PurchaseOrderStatus.SUBMITTED.canTransitionTo(PurchaseOrderStatus.CLOSED)).isFalse();
        assertThat(PurchaseOrderStatus.PARTIALLY_RECEIVED.canTransitionTo(PurchaseOrderStatus.CANCELLED)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(value = PurchaseOrderStatus.class, names = {"REJECTED", "CLOSED", "CANCELLED"})
    void terminalStatesAllowNoTransitions(PurchaseOrderStatus terminal) {
        assertThat(terminal.isTerminal()).isTrue();
        for (PurchaseOrderStatus target : PurchaseOrderStatus.values()) {
            assertThat(terminal.canTransitionTo(target)).isFalse();
        }
    }

    @Test
    void cancelledAndRejectedOrdersDoNotAcceptDeliveries() {
        assertThat(PurchaseOrderStatus.CANCELLED.acceptsDeliveries()).isFalse();
        assertThat(PurchaseOrderStatus.REJECTED.acceptsDeliveries()).isFalse();
        assertThat(PurchaseOrderStatus.DRAFT.acceptsDeliveries()).isFalse();
        assertThat(PurchaseOrderStatus.ACKNOWLEDGED.acceptsDeliveries()).isTrue();
    }
}
