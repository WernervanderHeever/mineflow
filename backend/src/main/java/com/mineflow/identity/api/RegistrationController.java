package com.mineflow.identity.api;

import com.mineflow.identity.api.IdentityDtos.RegisterOrganisationRequest;
import com.mineflow.identity.application.RegistrationService;
import com.mineflow.identity.application.RegistrationService.RegistrationResult;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public organisation registration. New organisations are PENDING until a platform admin approves them.
 */
@RestController
@RequestMapping("/api/v1/tenants")
@Tag(name = "Organisations")
public class RegistrationController {

    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RegistrationResult register(@Valid @RequestBody RegisterOrganisationRequest request) {
        return registrationService.register(request.name(), request.organisationType(), request.registrationNumber(),
                request.admin().email(), request.admin().password(), request.admin().firstName(),
                request.admin().lastName());
    }
}
