package com.mineflow.invoicing.api;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.mineflow.common.response.PageResponse;
import com.mineflow.invoicing.application.InvoiceDetails;
import com.mineflow.invoicing.application.InvoiceService;
import com.mineflow.invoicing.application.InvoiceService.InvoiceLineCommand;
import com.mineflow.invoicing.application.InvoiceService.SubmitInvoiceCommand;
import com.mineflow.invoicing.domain.InvoiceStatus;

import io.swagger.v3.oas.annotations.tags.Tag;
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

/**
 * Supplier invoice submission and retrieval. Validation (three-way matching) is exposed by the
 * reconciliation module at POST /api/v1/invoices/{id}/validate.
 */
@RestController
@RequestMapping("/api/v1/invoices")
@Tag(name = "Invoices")
public class InvoiceController {

    private final InvoiceService service;

    public InvoiceController(InvoiceService service) {
        this.service = service;
    }

    public record InvoiceLineRequest(
            @NotNull @Positive Integer lineNumber,
            UUID purchaseOrderItemId,
            @NotBlank @Size(max = 100) String itemCode,
            @Size(max = 500) String description,
            @NotNull @Positive @Digits(integer = 15, fraction = 4) BigDecimal quantity,
            @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal unitPrice,
            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal taxRate) {
    }

    public record SubmitInvoiceRequest(
            @NotNull UUID purchaseOrderId,
            @NotBlank @Size(max = 100) String invoiceNumber,
            @NotNull LocalDate invoiceDate,
            @NotBlank @Pattern(regexp = "^[A-Z]{3}$", message = "must be an ISO 4217 currency code") String currencyCode,
            @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal subtotal,
            @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal taxAmount,
            @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal totalAmount,
            @NotEmpty @Size(max = 500) List<@Valid @NotNull InvoiceLineRequest> items) {

        SubmitInvoiceCommand toCommand() {
            return new SubmitInvoiceCommand(purchaseOrderId, invoiceNumber.trim(), invoiceDate, currencyCode, subtotal,
                    taxAmount, totalAmount, items.stream()
                    .map(item -> new InvoiceLineCommand(item.lineNumber(), item.purchaseOrderItemId(), item.itemCode(),
                            item.description(), item.quantity(), item.unitPrice(), item.taxRate()))
                    .toList());
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SUPPLIER_ADMIN','SUPPLIER_OPERATOR','FINANCE_MANAGER','FINANCE_OFFICER')")
    public InvoiceDetails submit(@Valid @RequestBody SubmitInvoiceRequest request) {
        return service.submit(request.toCommand());
    }

    @GetMapping
    public PageResponse<InvoiceDetails> list(@RequestParam(required = false) InvoiceStatus status,
                                             @RequestParam(required = false) UUID purchaseOrderId,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "50") int size) {
        return service.list(status, purchaseOrderId, page, size);
    }

    @GetMapping("/{id}")
    public InvoiceDetails get(@PathVariable UUID id) {
        return service.get(id);
    }
}
