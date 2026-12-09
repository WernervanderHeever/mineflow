package com.mineflow.notification.application;

import java.time.Instant;
import java.util.UUID;

import com.mineflow.common.exception.NotFoundException;
import com.mineflow.common.response.PageRequests;
import com.mineflow.common.response.PageResponse;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.notification.domain.Notification;
import com.mineflow.notification.infrastructure.NotificationRepository;

import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {

    private final NotificationRepository notifications;

    public NotificationService(NotificationRepository notifications) {
        this.notifications = notifications;
    }

    public record NotificationView(UUID id, String eventType, String title, String message, String entityType,
                                   UUID entityId, Instant readAt, Instant createdAt) {

        static NotificationView from(Notification notification) {
            return new NotificationView(notification.getId(), notification.getEventType(), notification.getTitle(),
                    notification.getMessage(), notification.getEntityType(), notification.getEntityId(),
                    notification.getReadAt(), notification.getCreatedAt());
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationView> list(boolean unreadOnly, int page, int size) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        Page<Notification> result = unreadOnly
                ? notifications.findByTenantIdAndReadAtIsNull(tenantId, PageRequests.newestFirst(page, size))
                : notifications.findByTenantId(tenantId, PageRequests.newestFirst(page, size));
        return PageResponse.from(result, NotificationView::from);
    }

    @Transactional
    public NotificationView markRead(UUID notificationId) {
        UUID tenantId = SecurityUtils.currentUser().tenantId();
        Notification notification = notifications.findByIdAndTenantId(notificationId, tenantId)
                .orElseThrow(() -> new NotFoundException("Notification", notificationId));
        notification.markRead();
        return NotificationView.from(notification);
    }
}
