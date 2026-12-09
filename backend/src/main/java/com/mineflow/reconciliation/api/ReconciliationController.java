package com.mineflow.reconciliation.api;

import java.math.BigDecimal;
import java.util.UUID;

import com.mineflow.common.response.PageResponse;
import com.mineflow.reconciliation.application.ReconciliationDetails;
import com.mineflow.reconciliation.application.ReconciliationService;
import com.mineflow.reconciliation.application.ReconciliationService.SettingsView;
import com.mineflow.reconciliation.domain.DiscrepancyStatus;
import com.mineflow.reconciliation.domain.Reconciliation.Decision;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Reconciliation")
public class ReconciliationController {

    private static final String FINANCE_ROLES = "hasAnyRole('FINANCE_MANAGER','FINANCE_OFFICER','ORG_ADMIN')";

    private final ReconciliationService service;

    public ReconciliationController(ReconciliationService service) {
        this.service = service;
    }

    public record ReconcileRequest(@NotNull UUID invoiceId) {
    }

    public record ResolveRequest(@NotNull Decision decision, @NotBlank @Size(max = 1000) String comment) {
    }

    public record SettingsRequest(
            @NotNull @PositiveOrZero @DecimalMax("100") @Digits(integer = 3, fraction = 4) BigDecimal priceTolerancePercent,
            @NotNull @PositiveOrZero @DecimalMax("100") @Digits(integer = 3, fraction = 4) BigDecimal quantityTolerancePercent,
            @NotNull @PositiveOrZero @Digits(integer = 15, fraction = 4) BigDecimal amountTolerance,
            @NotNull Boolean autoApproveMatched) {
    }

    @PostMapping("/api/v1/reconciliation")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(FINANCE_ROLES)
    public ReconciliationDetails reconcile(@Valid @RequestBody ReconcileRequest request) {
        return service.reconcile(request.invoiceId());
    }

    /** Spec endpoint: validating an invoice runs three-way matching. */
    @PostMapping("/api/v1/invoices/{invoiceId}/validate")
    @PreAuthorize(FINANCE_ROLES)
    public ReconciliationDetails validateInvoice(@PathVariable UUID invoiceId) {
        return service.reconcile(invoiceId);
    }

    @GetMapping("/api/v1/invoices/{invoiceId}/reconciliation")
    public ReconciliationDetails latestForInvoice(@PathVariable UUID invoiceId) {
        return service.latestForInvoice(invoiceId);
    }

    @GetMapping("/api/v1/reconciliation/exceptions")
    public PageResponse<ReconciliationDetails.Discrepancy> exceptions(
            @RequestParam(required = false) DiscrepancyStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return service.listDiscrepancies(status, page, size);
    }

    @GetMapping("/api/v1/reconciliation/settings")
    @PreAuthorize(FINANCE_ROLES)
    public SettingsView settings() {
        return service.getSettings();
    }

    @PutMapping("/api/v1/reconciliation/settings")
    @PreAuthorize("hasAnyRole('FINANCE_MANAGER','ORG_ADMIN')")
    public SettingsView updateSettings(@Valid @RequestBody SettingsRequest request) {
        return service.updateSettings(request.priceTolerancePercent(), request.quantityTolerancePercent(),
                request.amountTolerance(), request.autoApproveMatched());
    }

    @GetMapping("/api/v1/reconciliation/{id}")
    public ReconciliationDetails get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping("/api/v1/reconciliation/{id}/resolve")
    @PreAuthorize(FINANCE_ROLES)
    public ReconciliationDetails resolve(@PathVariable UUID id, @Valid @RequestBody ResolveRequest request) {
        return service.resolve(id, request.decision(), request.comment());
    }
}
