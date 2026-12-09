package com.mineflow.identity.api;

import java.util.List;
import java.util.UUID;

import com.mineflow.identity.api.IdentityDtos.AddUserRequest;
import com.mineflow.identity.application.TenantUserService;
import com.mineflow.identity.application.TenantUserService.TenantUserView;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/users")
@Tag(name = "Organisation users")
public class TenantUserController {

    private final TenantUserService tenantUserService;

    public TenantUserController(TenantUserService tenantUserService) {
        this.tenantUserService = tenantUserService;
    }

    @GetMapping
    public List<TenantUserView> list(@PathVariable UUID tenantId) {
        return tenantUserService.list(tenantId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TenantUserView add(@PathVariable UUID tenantId, @Valid @RequestBody AddUserRequest request) {
        return tenantUserService.addUser(tenantId, request.email(), request.password(), request.firstName(),
                request.lastName(), request.roles());
    }

    @PostMapping("/{userId}/suspend")
    public TenantUserView suspend(@PathVariable UUID tenantId, @PathVariable UUID userId) {
        return tenantUserService.suspendUser(tenantId, userId);
    }
}
