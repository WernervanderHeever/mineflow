package com.mineflow.tenant.api;

import java.util.UUID;

import com.mineflow.tenant.api.TenantDtos.TenantResponse;
import com.mineflow.tenant.api.TenantDtos.UpdateTenantRequest;
import com.mineflow.tenant.application.TenantService;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Organisation profile. Registration (POST /api/v1/tenants) and organisation users live in the
 * identity module because they create user accounts.
 */
@RestController
@RequestMapping("/api/v1/tenants")
@Tag(name = "Organisations")
public class TenantController {

    private final TenantService tenantService;

    public TenantController(TenantService tenantService) {
        this.tenantService = tenantService;
    }

    @GetMapping("/{tenantId}")
    public TenantResponse get(@PathVariable UUID tenantId) {
        return TenantResponse.from(tenantService.get(tenantId));
    }

    @PutMapping("/{tenantId}")
    public TenantResponse update(@PathVariable UUID tenantId, @Valid @RequestBody UpdateTenantRequest request) {
        return TenantResponse.from(tenantService.updateProfile(tenantId, request.name(), request.registrationNumber()));
    }
}
