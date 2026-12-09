package com.mineflow.delivery.api;

import java.util.List;
import java.util.UUID;

import com.mineflow.common.response.PageResponse;
import com.mineflow.delivery.api.DeliveryDtos.CancelDeliveryRequest;
import com.mineflow.delivery.api.DeliveryDtos.ConfirmDeliveryRequest;
import com.mineflow.delivery.api.DeliveryDtos.CreateDeliveryRequest;
import com.mineflow.delivery.application.DeliveryDetails;
import com.mineflow.delivery.application.DeliveryService;
import com.mineflow.document.application.DocumentService.DocumentContent;
import com.mineflow.document.application.DocumentService.DocumentView;
import com.mineflow.document.domain.DocumentType;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.core.io.Resource;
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
@RequestMapping("/api/v1/deliveries")
@Tag(name = "Deliveries")
public class DeliveryController {

    private static final String SUPPLIER_ROLES = "hasAnyRole('SUPPLIER_ADMIN','SUPPLIER_OPERATOR')";

    private final DeliveryService service;

    public DeliveryController(DeliveryService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize(SUPPLIER_ROLES)
    public DeliveryDetails create(@Valid @RequestBody CreateDeliveryRequest request) {
        return service.create(request.purchaseOrderId(), request.expectedDate(), request.carrier(), request.notes(),
                request.lines());
    }

    @GetMapping
    public PageResponse<DeliveryDetails> list(@RequestParam(required = false) UUID purchaseOrderId,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "50") int size) {
        return service.list(purchaseOrderId, page, size);
    }

    @GetMapping("/{id}")
    public DeliveryDetails get(@PathVariable UUID id) {
        return service.get(id);
    }

    @PostMapping("/{id}/dispatch")
    @PreAuthorize(SUPPLIER_ROLES)
    public DeliveryDetails dispatch(@PathVariable UUID id) {
        return service.dispatch(id);
    }

    @PostMapping("/{id}/confirm-delivery")
    @PreAuthorize("hasAnyRole('SUPPLIER_ADMIN','SUPPLIER_OPERATOR','WAREHOUSE_MANAGER','ORG_ADMIN')")
    public DeliveryDetails confirmDelivery(@PathVariable UUID id,
                                           @RequestBody(required = false) ConfirmDeliveryRequest request) {
        boolean partial = request != null && Boolean.TRUE.equals(request.partial());
        return service.confirmDelivery(id, request == null ? null : request.deliveredAt(), partial);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize(SUPPLIER_ROLES)
    public DeliveryDetails cancel(@PathVariable UUID id, @Valid @RequestBody CancelDeliveryRequest request) {
        return service.cancel(id, request.reason());
    }

    @PostMapping(path = "/{id}/documents", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('SUPPLIER_ADMIN','SUPPLIER_OPERATOR','WAREHOUSE_MANAGER','ORG_ADMIN')")
    public DocumentView uploadDocument(@PathVariable UUID id,
                                       @RequestParam(defaultValue = "PROOF_OF_DELIVERY") DocumentType documentType,
                                       @RequestPart("file") MultipartFile file) {
        return service.uploadDocument(id, documentType, file);
    }

    @GetMapping("/{id}/documents")
    public List<DocumentView> listDocuments(@PathVariable UUID id) {
        return service.listDocuments(id);
    }

    @GetMapping("/{id}/documents/{documentId}")
    public ResponseEntity<Resource> downloadDocument(@PathVariable UUID id, @PathVariable UUID documentId) {
        DocumentContent content = service.downloadDocument(id, documentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.metadata().contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(content.metadata().fileName()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(content.resource());
    }
}
