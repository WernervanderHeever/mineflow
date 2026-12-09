package com.mineflow.tenant.api;

import java.util.UUID;

import com.mineflow.common.response.PageResponse;
import com.mineflow.tenant.api.TenantDtos.CreateRelationshipRequest;
import com.mineflow.tenant.api.TenantDtos.RelationshipResponse;
import com.mineflow.tenant.application.SupplierRelationshipService;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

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
@RequestMapping("/api/v1/supplier-relationships")
@Tag(name = "Supplier relationships")
public class SupplierRelationshipController {

    private final SupplierRelationshipService service;

    public SupplierRelationshipController(SupplierRelationshipService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('ORG_ADMIN','PROCUREMENT_MANAGER')")
    public RelationshipResponse create(@Valid @RequestBody CreateRelationshipRequest request) {
        return RelationshipResponse.from(service.create(request.supplierTenantId(), request.supplierCode()));
    }

    @GetMapping
    public PageResponse<RelationshipResponse> list(@RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "50") int size) {
        return PageResponse.from(service.list(page, size), RelationshipResponse::from);
    }

    @GetMapping("/{relationshipId}")
    public RelationshipResponse get(@PathVariable UUID relationshipId) {
        return RelationshipResponse.from(service.get(relationshipId));
    }

    @PostMapping("/{relationshipId}/accept")
    @PreAuthorize("hasAnyRole('SUPPLIER_ADMIN','ORG_ADMIN')")
    public RelationshipResponse accept(@PathVariable UUID relationshipId) {
        return RelationshipResponse.from(service.accept(relationshipId));
    }

    @PostMapping("/{relationshipId}/suspend")
    @PreAuthorize("hasAnyRole('SUPPLIER_ADMIN','ORG_ADMIN','PROCUREMENT_MANAGER')")
    public RelationshipResponse suspend(@PathVariable UUID relationshipId) {
        return RelationshipResponse.from(service.suspend(relationshipId));
    }
}
