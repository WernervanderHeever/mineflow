package com.mineflow.notification.infrastructure;

import java.util.Optional;
import java.util.UUID;

import com.mineflow.notification.domain.Notification;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    Page<Notification> findByTenantId(UUID tenantId, Pageable pageable);

    Page<Notification> findByTenantIdAndReadAtIsNull(UUID tenantId, Pageable pageable);

    Optional<Notification> findByIdAndTenantId(UUID id, UUID tenantId);

    boolean existsByTenantIdAndEventId(UUID tenantId, UUID eventId);

    long countByTenantIdAndEventType(UUID tenantId, String eventType);
}
