package com.mineflow.procurement.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.mineflow.procurement.application.PurchaseOrderCommand;
import com.mineflow.procurement.application.PurchaseOrderDetails;
import com.mineflow.procurement.domain.PurchaseOrderStatus;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public final class PurchaseOrderDtos {

    private PurchaseOrderDtos() {
    }

    public record LineItemRequest(
            @NotNull @Positive Integer lineNumber,
            @NotBlank @Size(max = 100) String itemCode,
            @NotBlank @Size(max = 500) String description,
            @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal quantity,
            @NotBlank @Size(max = 30) String unitOfMeasure,
            @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal unitPrice,
            @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 4) BigDecimal taxRate) {
    }

    public record PurchaseOrderRequest(
            @NotNull UUID supplierTenantId,
            @Size(max = 150) String externalReference,
            @NotBlank @Size(max = 100) String orderNumber,
            @NotNull LocalDate orderDate,
            @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "must be an ISO 4217 currency code") String currencyCode,
            @NotEmpty @Size(max = 500) List<@Valid @NotNull LineItemRequest> items) {

        public PurchaseOrderCommand toCommand() {
            return new PurchaseOrderCommand(supplierTenantId,
                    externalReference == null || externalReference.isBlank() ? null : externalReference.trim(),
                    orderNumber.trim(), orderDate, currencyCode,
                    items.stream().map(item -> new PurchaseOrderCommand.Line(item.lineNumber(), item.itemCode(),
                            item.description(), item.quantity(), item.unitOfMeasure(), item.unitPrice(),
                            item.taxRate())).toList());
        }
    }

    public record ConfirmRequest(
            @NotNull Boolean accepted,
            @Size(max = 100) String supplierReference,
            LocalDate estimatedDeliveryDate,
            @Size(max = 1000) String comments) {
    }

    public record ReasonRequest(@NotBlank @Size(max = 1000) String reason) {
    }

    /** Compact response for supplier confirmation, matching the specification's contract. */
    public record ConfirmationResponse(UUID purchaseOrderId, PurchaseOrderStatus status, String supplierReference,
                                       Instant updatedAt) {

        public static ConfirmationResponse from(PurchaseOrderDetails details) {
            return new ConfirmationResponse(details.id(), details.status(), details.supplierReference(),
                    details.updatedAt());
        }
    }
}
