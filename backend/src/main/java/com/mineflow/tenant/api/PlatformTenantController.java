package com.mineflow.tenant.api;

import java.util.UUID;

import com.mineflow.common.response.PageResponse;
import com.mineflow.tenant.api.TenantDtos.TenantResponse;
import com.mineflow.tenant.application.TenantService;
import com.mineflow.tenant.domain.TenantStatus;

import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Platform administration: organisations stay PENDING until approved here.
 */
@RestController
@RequestMapping("/api/v1/platform/tenants")
@PreAuthorize("hasRole('PLATFORM_ADMIN')")
@Tag(name = "Platform administration")
public class PlatformTenantController {

    private final TenantService tenantService;

    public PlatformTenantController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    @GetMapping
    public PageResponse<TenantResponse> list(@RequestParam(required = false) TenantStatus status,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "50") int size) {
        return PageResponse.from(tenantService.listForPlatform(status, page, size), TenantResponse::from);
    }

    @PostMapping("/{tenantId}/activate")
    public TenantResponse activate(@PathVariable UUID tenantId) {
        return TenantResponse.from(tenantService.activate(tenantId));
    }

    @PostMapping("/{tenantId}/suspend")
    public TenantResponse suspend(@PathVariable UUID tenantId) {
        return TenantResponse.from(tenantService.suspend(tenantId));
    }
}
