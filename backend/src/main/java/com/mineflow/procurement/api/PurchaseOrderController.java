package com.mineflow.procurement.api;

import java.util.UUID;

import com.mineflow.common.response.PageResponse;
import com.mineflow.procurement.api.PurchaseOrderDtos.ConfirmRequest;
import com.mineflow.procurement.api.PurchaseOrderDtos.ConfirmationResponse;
import com.mineflow.procurement.api.PurchaseOrderDtos.PurchaseOrderRequest;
import com.mineflow.procurement.api.PurchaseOrderDtos.ReasonRequest;
import com.mineflow.procurement.application.PurchaseOrderDetails;
import com.mineflow.procurement.application.PurchaseOrderService;
import com.mineflow.procurement.application.PurchaseOrderSummary;
import com.mineflow.procurement.domain.PurchaseOrderStatus;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/purchase-orders")
@Tag(name = "Purchase orders")
public class PurchaseOrderController {

    private static final String BUYER_ROLES = "hasAnyRole('ORG_ADMIN','PROCUREMENT_MANAGER','PROCUREMENT_OFFICER')";
    private static final String SUPPLIER_ROLES = "hasAnyRole('SUPPLIER_ADMIN','SUPPLIER_OPERATOR')";

    private final PurchaseOrderService service;

    public PurchaseOrderController(PurchaseOrderService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(BUYER_ROLES)
    public PurchaseOrderDetails create(
            @Parameter(description = "Recommended. Retries with the same key return the original response.")
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody PurchaseOrderRequest request) {
        return service.create(request.toCommand());
    }

    @GetMapping
    public PageResponse<PurchaseOrderSummary> list(@RequestParam(required = false) PurchaseOrderStatus status,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "50") int size) {
        return service.list(status, page, size);
    }

    @GetMapping("/{id}")
    public PurchaseOrderDetails get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PutMapping("/{id}")
    @PreAuthorize(BUYER_ROLES)
    public PurchaseOrderDetails update(@PathVariable UUID id, @Valid @RequestBody PurchaseOrderRequest request) {
        return service.update(id, request.toCommand());
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize(BUYER_ROLES)
    public PurchaseOrderDetails submit(@PathVariable UUID id) {
        return service.submit(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ORG_ADMIN','PROCUREMENT_MANAGER')")
    public PurchaseOrderDetails cancel(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return service.cancel(id, request.reason());
    }

    @PostMapping("/{id}/close")
    @PreAuthorize("hasAnyRole('ORG_ADMIN','PROCUREMENT_MANAGER')")
    public PurchaseOrderDetails close(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return service.close(id, request.reason());
    }

    @PostMapping("/{id}/confirm")
    @PreAuthorize(SUPPLIER_ROLES)
    public ConfirmationResponse confirm(@PathVariable UUID id, @Valid @RequestBody ConfirmRequest request) {
        return ConfirmationResponse.from(service.confirm(id, request.accepted(), request.supplierReference(),
                request.estimatedDeliveryDate(), request.comments()));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize(SUPPLIER_ROLES)
    public ConfirmationResponse reject(@PathVariable UUID id, @Valid @RequestBody ReasonRequest request) {
        return ConfirmationResponse.from(service.reject(id, request.reason()));
    }
}
