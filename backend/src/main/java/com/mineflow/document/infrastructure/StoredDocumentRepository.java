package com.mineflow.document.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mineflow.document.domain.StoredDocument;

import org.springframework.data.jpa.repository.JpaRepository;

public interface StoredDocumentRepository extends JpaRepository<StoredDocument, UUID> {

    List<StoredDocument> findByOwnerTenantIdAndEntityTypeAndEntityIdOrderByCreatedAtAsc(UUID ownerTenantId,
                                                                                         String entityType,
                                                                                         UUID entityId);

    Optional<StoredDocument> findByIdAndOwnerTenantIdAndEntityTypeAndEntityId(UUID id, UUID ownerTenantId,
                                                                             String entityType, UUID entityId);
}
