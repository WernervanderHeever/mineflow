package com.mineflow.tenant.api;

import java.time.Instant;
import java.util.UUID;

import com.mineflow.tenant.domain.OrganisationType;
import com.mineflow.tenant.domain.RelationshipStatus;
import com.mineflow.tenant.domain.SupplierRelationship;
import com.mineflow.tenant.domain.Tenant;
import com.mineflow.tenant.domain.TenantStatus;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class TenantDtos {

    private TenantDtos() {
    }

    public record TenantResponse(UUID id, String name, OrganisationType organisationType, String registrationNumber,
                                 TenantStatus status, Instant createdAt, Instant updatedAt) {

        public static TenantResponse from(Tenant tenant) {
            return new TenantResponse(tenant.getId(), tenant.getName(), tenant.getOrganisationType(),
                    tenant.getRegistrationNumber(), tenant.getStatus(), tenant.getCreatedAt(), tenant.getUpdatedAt());
        }
    }

    public record UpdateTenantRequest(
            @NotBlank @Size(max = 255) String name,
            @Size(max = 100) String registrationNumber) {
    }

    public record SupplierResponse(UUID id, String name, OrganisationType organisationType, String registrationNumber) {

        public static SupplierResponse from(Tenant tenant) {
            return new SupplierResponse(tenant.getId(), tenant.getName(), tenant.getOrganisationType(),
                    tenant.getRegistrationNumber());
        }
    }

    public record CreateRelationshipRequest(
            @NotNull UUID supplierTenantId,
            @Size(max = 100) String supplierCode) {
    }

    public record RelationshipResponse(UUID id, UUID customerTenantId, String customerName, UUID supplierTenantId,
                                       String supplierName, String supplierCode, RelationshipStatus status,
                                       Instant createdAt, Instant updatedAt) {

        public static RelationshipResponse from(SupplierRelationship relationship, java.util.Map<UUID, String> names) {
            return new RelationshipResponse(relationship.getId(), relationship.getCustomerTenantId(),
                    names.get(relationship.getCustomerTenantId()), relationship.getSupplierTenantId(),
                    names.get(relationship.getSupplierTenantId()), relationship.getSupplierCode(),
                    relationship.getStatus(), relationship.getCreatedAt(), relationship.getUpdatedAt());
        }
    }
}
