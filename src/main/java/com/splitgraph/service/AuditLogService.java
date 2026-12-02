package com.splitgraph.service;

import com.splitgraph.dto.v2.AuditAndNotificationDtos.AuditLogResponse;
import com.splitgraph.model.AuditLog;
import com.splitgraph.repository.AuditLogRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogService {

    private final AuditLogRepository auditLogRepository;

    public AuditLogService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(Long actorId, String actorEmail, Long groupId, String action,
                    String entityType, String entityId, String summary,
                    String metadataJson, String ipAddress) {
        AuditLog entry = new AuditLog(
                actorId,
                actorEmail,
                groupId,
                action,
                entityType,
                entityId,
                summary,
                metadataJson,
                ipAddress
        );
        auditLogRepository.save(entry);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> getGroupAuditLogs(Long groupId, Pageable pageable) {
        return auditLogRepository.findByGroupIdOrderByCreatedAtDesc(groupId, pageable)
                .map(this::toDto);
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> getAllAuditLogs(Pageable pageable) {
        return auditLogRepository.findAllByOrderByCreatedAtDesc(pageable)
                .map(this::toDto);
    }

    private AuditLogResponse toDto(AuditLog log) {
        return new AuditLogResponse(
                log.getId(),
                log.getActorId(),
                log.getActorEmail(),
                log.getGroupId(),
                log.getAction(),
                log.getEntityType(),
                log.getEntityId(),
                log.getSummary(),
                log.getIpAddress(),
                log.getCreatedAt()
        );
    }
}
