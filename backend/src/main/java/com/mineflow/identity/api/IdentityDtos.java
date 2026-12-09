package com.mineflow.identity.api;

import java.util.Set;
import java.util.UUID;

import com.mineflow.identity.domain.Role;
import com.mineflow.tenant.domain.OrganisationType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public final class IdentityDtos {

    private IdentityDtos() {
    }

    public record LoginRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(max = 128) String password,
            UUID tenantId) {
    }

    public record RefreshRequest(@NotBlank @Size(max = 200) String refreshToken) {
    }

    public record AdminUserRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 12, max = 128) String password,
            @NotBlank @Size(max = 100) String firstName,
            @NotBlank @Size(max = 100) String lastName) {
    }

    public record RegisterOrganisationRequest(
            @NotBlank @Size(max = 255) String name,
            @NotNull OrganisationType organisationType,
            @Size(max = 100) String registrationNumber,
            @NotNull @Valid AdminUserRequest admin) {
    }

    public record AddUserRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @Size(max = 128) String password,
            @Size(max = 100) String firstName,
            @Size(max = 100) String lastName,
            @NotEmpty Set<Role> roles) {
    }
}
