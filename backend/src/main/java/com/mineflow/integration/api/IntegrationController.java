package com.mineflow.integration.api;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mineflow.common.response.PageResponse;
import com.mineflow.integration.application.IntegrationService;
import com.mineflow.integration.application.IntegrationService.ExportResult;
import com.mineflow.integration.application.IntegrationService.IntegrationView;
import com.mineflow.integration.application.IntegrationService.RunView;
import com.mineflow.integration.domain.IntegrationEnums.Environment;
import com.mineflow.integration.domain.IntegrationEnums.SystemType;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/integrations")
@PreAuthorize("hasAnyRole('ORG_ADMIN','SUPPLIER_ADMIN')")
@Tag(name = "Integrations")
public class IntegrationController {

    private final IntegrationService service;

    public IntegrationController(IntegrationService service) {
        this.service = service;
    }

    public record CreateIntegrationRequest(
            @NotNull SystemType systemType,
            @NotBlank @Size(max = 255) String integrationName,
            @NotNull Environment environment,
            @Size(max = 50) Map<@NotBlank @Size(max = 100) String, @Size(max = 2000) String> configuration,
            @Size(max = 20) Map<@NotBlank @Size(max = 100) String, @Size(max = 4000) String> credentials,
            @Min(5) @Max(10080) Integer syncFrequencyMinutes) {
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IntegrationView create(@Valid @RequestBody CreateIntegrationRequest request) {
        return service.create(request.systemType(), request.integrationName(), request.environment(),
                request.configuration(), request.credentials(), request.syncFrequencyMinutes());
    }

    @GetMapping
    public List<IntegrationView> list() {
        return service.list();
    }

    @GetMapping("/{id}")
    public IntegrationView get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping("/{id}/test")
    public RunView test(@PathVariable UUID id) {
        return service.testConnection(id);
    }

    @PostMapping("/{id}/sync")
    public RunView sync(@PathVariable UUID id) {
        return service.sync(id);
    }

    @PostMapping(path = "/{id}/files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public RunView importFile(@PathVariable UUID id, @RequestPart("file") MultipartFile file) {
        return service.importFile(id, file);
    }

    @PostMapping("/{id}/export-invoices")
    public ResponseEntity<byte[]> exportInvoices(@PathVariable UUID id) {
        ExportResult result = service.exportApprovedInvoices(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(result.file().contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(result.file().fileName()).build().toString())
                .header("X-Integration-Run-Id", result.run().id().toString())
                .body(result.file().content());
    }

    @PostMapping("/{id}/disable")
    public IntegrationView disable(@PathVariable UUID id) {
        return service.setEnabled(id, false);
    }

    @PostMapping("/{id}/enable")
    public IntegrationView enable(@PathVariable UUID id) {
        return service.setEnabled(id, true);
    }

    @GetMapping("/{id}/logs")
    public PageResponse<RunView> logs(@PathVariable UUID id,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "50") int size) {
        return service.logs(id, page, size);
    }
}
