package com.mineflow.audit.api;

import java.util.UUID;

import com.mineflow.audit.application.AuditService;
import com.mineflow.audit.application.AuditService.AuditEventView;
import com.mineflow.common.response.PageResponse;

import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/audit-events")
@Tag(name = "Audit")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('AUDITOR','ORG_ADMIN','SUPPLIER_ADMIN','PROCUREMENT_MANAGER','FINANCE_MANAGER','PLATFORM_ADMIN')")
    public PageResponse<AuditEventView> search(@RequestParam(required = false) String entityType,
                                               @RequestParam(required = false) UUID entityId,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "50") int size) {
        return auditService.search(entityType, entityId, page, size);
    }
}
