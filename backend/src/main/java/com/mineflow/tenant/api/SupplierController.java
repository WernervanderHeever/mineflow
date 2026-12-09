package com.mineflow.tenant.api;

import java.util.UUID;

import com.mineflow.common.response.PageResponse;
import com.mineflow.tenant.api.TenantDtos.SupplierResponse;
import com.mineflow.tenant.application.TenantService;

import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Directory of active supplier organisations. Suppliers self-register as organisations
 * (POST /api/v1/tenants with organisationType SUPPLIER) and maintain a single profile.
 */
@RestController
@RequestMapping("/api/v1/suppliers")
@Tag(name = "Suppliers")
public class SupplierController {

    private final TenantService tenantService;

    public SupplierController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    @GetMapping
    public PageResponse<SupplierResponse> list(@RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "50") int size) {
        return PageResponse.from(tenantService.listActiveSuppliers(page, size), SupplierResponse::from);
    }

    @GetMapping("/{supplierId}")
    public SupplierResponse get(@PathVariable UUID supplierId) {
        return SupplierResponse.from(tenantService.getActiveSupplier(supplierId));
    }
}
