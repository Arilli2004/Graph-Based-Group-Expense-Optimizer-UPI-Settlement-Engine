package com.splitgraph.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitgraph.dto.v2.AuditAndNotificationDtos.NotificationResponse;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.Notification;
import com.splitgraph.model.User;
import com.splitgraph.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;

    public NotificationService(NotificationRepository notificationRepository,
                               SimpMessagingTemplate messagingTemplate,
                               ObjectMapper objectMapper) {
        this.notificationRepository = notificationRepository;
        this.messagingTemplate = messagingTemplate;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void broadcastGroupEvent(ExpenseGroup group, Long actorId, String eventType,
                                    String title, String message, Map<String, Object> extraPayload) {
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("event", eventType);
        envelope.put("groupId", group.getId());
        envelope.put("title", title);
        envelope.put("message", message);
        envelope.put("timestamp", Instant.now().toString());
        if (extraPayload != null) {
            envelope.putAll(extraPayload);
        }

        String json = toJson(envelope);
        for (User member : group.getMembers()) {
            if (actorId != null && actorId.equals(member.getId())) {
                continue;
            }
            notificationRepository.save(new Notification(member.getId(), group.getId(), eventType, title, message, json));
        }

        try {
            messagingTemplate.convertAndSend("/topic/groups/" + group.getId(), envelope);
        } catch (Exception ex) {
            log.warn("WebSocket broadcast failed for group {}: {}", group.getId(), ex.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public List<NotificationResponse> getForUser(Long userId) {
        return notificationRepository.findTop30ByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional
    public void markRead(Long notificationId, Long userId) {
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        if (notification.getUserId().equals(userId)) {
            notification.setRead(true);
            notificationRepository.save(notification);
        }
    }

    private NotificationResponse toDto(Notification n) {
        return new NotificationResponse(
                n.getId(), n.getUserId(), n.getGroupId(), n.getEventType(),
                n.getTitle(), n.getMessage(), n.isRead(), n.getPayloadJson(), n.getCreatedAt()
        );
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }
}
