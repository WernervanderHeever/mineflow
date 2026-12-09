package com.mineflow.delivery.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.mineflow.delivery.application.DeliveryService.DeliveryLine;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public final class DeliveryDtos {

    private DeliveryDtos() {
    }

    public record DeliveryLineRequest(
            @NotNull UUID purchaseOrderItemId,
            @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal quantity) {
    }

    public record CreateDeliveryRequest(
            @NotNull UUID purchaseOrderId,
            Instant expectedDate,
            @Size(max = 255) String carrier,
            @Size(max = 1000) String notes,
            @NotEmpty @Size(max = 500) List<@Valid @NotNull DeliveryLineRequest> items) {

        public List<DeliveryLine> lines() {
            return items.stream().map(item -> new DeliveryLine(item.purchaseOrderItemId(), item.quantity())).toList();
        }
    }

    public record ConfirmDeliveryRequest(Instant deliveredAt, Boolean partial) {
    }

    public record CancelDeliveryRequest(@NotBlank @Size(max = 1000) String reason) {
    }
}
