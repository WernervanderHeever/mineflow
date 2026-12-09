package com.mineflow.notification.api;

import java.util.UUID;

import com.mineflow.common.response.PageResponse;
import com.mineflow.notification.application.NotificationService;
import com.mineflow.notification.application.NotificationService.NotificationView;

import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@Tag(name = "Notifications")
public class NotificationController {

    private final NotificationService service;

    public NotificationController(NotificationService service) {
        this.service = service;
    }

    @GetMapping
    public PageResponse<NotificationView> list(@RequestParam(defaultValue = "false") boolean unreadOnly,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "50") int size) {
        return service.list(unreadOnly, page, size);
    }

    @PostMapping("/{id}/read")
    public NotificationView markRead(@PathVariable UUID id) {
        return service.markRead(id);
    }
}
