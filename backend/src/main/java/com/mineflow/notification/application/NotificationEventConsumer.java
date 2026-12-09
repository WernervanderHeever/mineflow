package com.mineflow.notification.application;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mineflow.common.config.RabbitConfig;
import com.mineflow.common.events.EventTypes;
import com.mineflow.common.events.ProcessedMessageStore;
import com.mineflow.identity.application.IdentityFacade;
import com.mineflow.notification.domain.Notification;
import com.mineflow.notification.infrastructure.EmailSender;
import com.mineflow.notification.infrastructure.NotificationRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Turns domain events into in-app notifications and emails. Idempotent: each event is processed at
 * most once per consumer (processed_messages). Notification failures never affect the business
 * transaction that produced the event, because they happen asynchronously after it committed.
 */
@Component
public class NotificationEventConsumer {

    static final String CONSUMER = "notifications";
    private static final Logger log = LoggerFactory.getLogger(NotificationEventConsumer.class);

    private final ObjectMapper objectMapper;
    private final ProcessedMessageStore processedMessages;
    private final NotificationRepository notifications;
    private final IdentityFacade identity;
    private final EmailSender emailSender;

    public NotificationEventConsumer(ObjectMapper objectMapper, ProcessedMessageStore processedMessages,
                                     NotificationRepository notifications, IdentityFacade identity,
                                     EmailSender emailSender) {
        this.objectMapper = objectMapper;
        this.processedMessages = processedMessages;
        this.notifications = notifications;
        this.identity = identity;
        this.emailSender = emailSender;
    }

    @RabbitListener(queues = RabbitConfig.NOTIFICATION_QUEUE)
    @Transactional
    public void onEvent(Message message) {
        Map<String, Object> envelope;
        try {
            envelope = objectMapper.readValue(message.getBody(), new TypeReference<Map<String, Object>>() {
            });
        } catch (IOException e) {
            // A malformed message will never succeed: dead-letter it immediately instead of retrying.
            throw new AmqpRejectAndDontRequeueException("Unreadable event payload", e);
        }
        Object correlationId = envelope.get("correlationId");
        if (correlationId != null) {
            MDC.put("correlationId", correlationId.toString());
        }
        try {
            handle(envelope);
        } finally {
            MDC.remove("correlationId");
        }
    }

    @SuppressWarnings("unchecked")
    void handle(Map<String, Object> envelope) {
        UUID eventId = UUID.fromString(String.valueOf(envelope.get("eventId")));
        String eventType = String.valueOf(envelope.get("eventType"));
        if (!processedMessages.markProcessed(CONSUMER, eventId)) {
            log.debug("Event {} already processed; skipping", eventId);
            return;
        }
        Map<String, Object> payload = envelope.get("payload") instanceof Map<?, ?> map
                ? (Map<String, Object>) map : Map.of();
        NotificationMessages.Message text = NotificationMessages.forEvent(eventType, payload);
        if (text == null) {
            return;
        }

        Set<UUID> recipients = new LinkedHashSet<>();
        if (payload.get(EventTypes.RECIPIENTS) instanceof List<?> list) {
            list.forEach(value -> recipients.add(UUID.fromString(String.valueOf(value))));
        } else if (envelope.get("tenantId") != null) {
            recipients.add(UUID.fromString(String.valueOf(envelope.get("tenantId"))));
        }

        String aggregateType = envelope.get("aggregateType") == null ? null : envelope.get("aggregateType").toString();
        UUID aggregateId = envelope.get("aggregateId") == null ? null
                : UUID.fromString(envelope.get("aggregateId").toString());

        List<String> emails = new ArrayList<>();
        for (UUID tenantId : recipients) {
            if (!notifications.existsByTenantIdAndEventId(tenantId, eventId)) {
                notifications.save(new Notification(tenantId, eventId, eventType, text.title(), text.body(),
                        aggregateType, aggregateId));
            }
            if (NotificationMessages.EMAIL_EVENTS.contains(eventType)) {
                emails.addAll(identity.activeUserEmails(tenantId));
            }
        }
        if (!emails.isEmpty()) {
            emailSender.send(emails, "[MineFlow] " + text.title(), text.body());
        }
    }
}
