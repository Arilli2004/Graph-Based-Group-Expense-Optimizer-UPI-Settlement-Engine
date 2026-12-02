package com.splitgraph.dto.v2;

import java.time.Instant;

public final class AuditAndNotificationDtos {

    private AuditAndNotificationDtos() {
    }

    public record AuditLogResponse(
            Long id,
            Long actorId,
            String actorEmail,
            Long groupId,
            String action,
            String entityType,
            String entityId,
            String summary,
            String ipAddress,
            Instant createdAt
    ) {
    }

    public record NotificationResponse(
            Long id,
            Long userId,
            Long groupId,
            String eventType,
            String title,
            String message,
            boolean read,
            String payloadJson,
            Instant createdAt
    ) {
    }
}
