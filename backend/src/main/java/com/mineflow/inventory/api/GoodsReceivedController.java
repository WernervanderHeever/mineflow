package com.mineflow.inventory.api;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import com.mineflow.common.response.PageResponse;
import com.mineflow.inventory.application.GoodsReceivedDetails;
import com.mineflow.inventory.application.GoodsReceivedService;
import com.mineflow.inventory.application.GoodsReceivedService.ReceiptLineCommand;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/goods-received")
@Tag(name = "Goods received")
public class GoodsReceivedController {

    private final GoodsReceivedService service;

    public GoodsReceivedController(GoodsReceivedService service) {
        this.service = service;
    }

    public record ReceiptLineRequest(
            @NotNull UUID purchaseOrderItemId,
            @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal quantityReceived,
            @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal quantityRejected,
            @Size(max = 500) String rejectionReason) {
    }

    public record RecordGoodsReceivedRequest(
            @NotNull UUID purchaseOrderId,
            UUID deliveryId,
            @NotBlank @Size(max = 100) String receiptReference,
            @Size(max = 1000) String notes,
            @NotEmpty @Size(max = 500) List<@Valid @NotNull ReceiptLineRequest> items) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('WAREHOUSE_MANAGER','ORG_ADMIN')")
    public GoodsReceivedDetails record(@Valid @RequestBody RecordGoodsReceivedRequest request) {
        return service.record(request.purchaseOrderId(), request.deliveryId(), request.receiptReference().trim(),
                request.notes(), request.items().stream()
                        .map(item -> new ReceiptLineCommand(item.purchaseOrderItemId(), item.quantityReceived(),
                                item.quantityRejected(), item.rejectionReason()))
                        .toList());
    }

    @GetMapping
    public PageResponse<GoodsReceivedDetails> list(@RequestParam(required = false) UUID purchaseOrderId,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "50") int size) {
        return service.list(purchaseOrderId, page, size);
    }

    @GetMapping("/{id}")
    public GoodsReceivedDetails get(@PathVariable UUID id) {
        return service.get(id);
    }
}
