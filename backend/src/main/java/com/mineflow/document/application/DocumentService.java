package com.mineflow.document.application;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

import com.mineflow.audit.application.AuditService;
import com.mineflow.common.config.MineflowProperties;
import com.mineflow.common.exception.BadRequestException;
import com.mineflow.common.exception.NotFoundException;
import com.mineflow.common.security.CurrentUser;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.util.Hashing;
import com.mineflow.common.util.Payloads;
import com.mineflow.document.domain.DocumentType;
import com.mineflow.document.domain.StoredDocument;
import com.mineflow.document.infrastructure.DocumentStorage;
import com.mineflow.document.infrastructure.StoredDocumentRepository;

import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Stores and retrieves documents attached to business records. Callers (e.g. the delivery module)
 * must authorise access to the owning record before calling this service.
 */
@Service
public class DocumentService {

    private final StoredDocumentRepository documents;
    private final DocumentStorage storage;
    private final MineflowProperties properties;
    private final AuditService audit;

    public DocumentService(StoredDocumentRepository documents, DocumentStorage storage, MineflowProperties properties,
                           AuditService audit) {
        this.documents = documents;
        this.storage = storage;
        this.properties = properties;
        this.audit = audit;
    }

    public record DocumentView(UUID id, String entityType, UUID entityId, DocumentType documentType, String fileName,
                               String contentType, long sizeBytes, String sha256, UUID uploadedByTenantId,
                               Instant createdAt) {

        static DocumentView from(StoredDocument document) {
            return new DocumentView(document.getId(), document.getEntityType(), document.getEntityId(),
                    document.getDocumentType(), document.getFileName(), document.getContentType(),
                    document.getSizeBytes(), document.getSha256(), document.getUploadedByTenantId(),
                    document.getCreatedAt());
        }
    }

    public record DocumentContent(DocumentView metadata, Resource resource) {
    }

    @Transactional
    public DocumentView store(UUID ownerTenantId, String entityType, UUID entityId, DocumentType documentType,
                              MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException("empty-file", "The uploaded file is empty.");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        if (!properties.documents().allowedContentTypes().contains(contentType)) {
            throw new BadRequestException("unsupported-file-type",
                    "Allowed file types: " + properties.documents().allowedContentTypes());
        }
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw new BadRequestException("unreadable-file", "The uploaded file could not be read.");
        }
        if (!matchesSignature(contentType, content)) {
            throw new BadRequestException("file-content-mismatch", "The file content does not match its declared type.");
        }

        CurrentUser user = SecurityUtils.currentUser();
        UUID documentId = UUID.randomUUID();
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String key = "%s/%d/%02d/%s".formatted(ownerTenantId, today.getYear(), today.getMonthValue(), documentId);
        try {
            storage.store(key, new ByteArrayInputStream(content));
        } catch (IOException e) {
            throw new IllegalStateException("Could not store document", e);
        }
        StoredDocument document = documents.save(new StoredDocument(documentId, ownerTenantId, user.tenantId(),
                user.userId(), entityType, entityId, documentType, sanitiseFileName(file.getOriginalFilename()),
                contentType, content.length, Hashing.sha256Hex(content), key));
        audit.record(ownerTenantId, entityType, entityId, "DOCUMENT_UPLOADED", null,
                Payloads.of("documentId", documentId, "documentType", documentType, "sha256", document.getSha256()));
        return DocumentView.from(document);
    }

    @Transactional(readOnly = true)
    public List<DocumentView> list(UUID ownerTenantId, String entityType, UUID entityId) {
        return documents.findByOwnerTenantIdAndEntityTypeAndEntityIdOrderByCreatedAtAsc(ownerTenantId, entityType,
                entityId).stream().map(DocumentView::from).toList();
    }

    @Transactional(readOnly = true)
    public DocumentContent load(UUID documentId, UUID ownerTenantId, String entityType, UUID entityId) {
        StoredDocument document = documents.findByIdAndOwnerTenantIdAndEntityTypeAndEntityId(documentId, ownerTenantId,
                entityType, entityId).orElseThrow(() -> new NotFoundException("Document", documentId));
        try {
            return new DocumentContent(DocumentView.from(document), storage.load(document.getStorageKey()));
        } catch (IOException e) {
            throw new NotFoundException("Document", documentId);
        }
    }

    static String sanitiseFileName(String original) {
        if (original == null || original.isBlank()) {
            return "document";
        }
        String name = original.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1);
        name = name.replaceAll("[^A-Za-z0-9._ -]", "_");
        return name.length() > 200 ? name.substring(name.length() - 200) : name;
    }

    static boolean matchesSignature(String contentType, byte[] content) {
        return switch (contentType) {
            case "application/pdf" -> startsWith(content, new byte[]{'%', 'P', 'D', 'F'});
            case "image/png" -> startsWith(content, new byte[]{(byte) 0x89, 'P', 'N', 'G'});
            case "image/jpeg" -> startsWith(content, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
            default -> false;
        };
    }

    private static boolean startsWith(byte[] content, byte[] prefix) {
        return content.length >= prefix.length && Arrays.equals(content, 0, prefix.length, prefix, 0, prefix.length);
    }
}
