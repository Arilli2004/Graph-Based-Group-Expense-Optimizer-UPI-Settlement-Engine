package com.splitgraph.controller.v2;

import com.splitgraph.dto.v2.AuditAndNotificationDtos.AuditLogResponse;
import com.splitgraph.dto.v2.AuditAndNotificationDtos.NotificationResponse;
import com.splitgraph.dto.v2.FraudDtosV2.FraudEventResponse;
import com.splitgraph.dto.v2.FraudDtosV2.ReviewFraudEventRequest;
import com.splitgraph.exception.ForbiddenException;
import com.splitgraph.model.PlatformRole;
import com.splitgraph.security.GroupAuthorizationService;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.service.AuditLogService;
import com.splitgraph.service.FraudDetectionService;
import com.splitgraph.service.NotificationService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v2")
@SecurityRequirement(name = "bearerAuth")
public class GovernanceV2Controller {

    private final FraudDetectionService fraudDetectionService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final GroupAuthorizationService authorizationService;

    public GovernanceV2Controller(FraudDetectionService fraudDetectionService,
                                  AuditLogService auditLogService,
                                  NotificationService notificationService,
                                  GroupAuthorizationService authorizationService) {
        this.fraudDetectionService = fraudDetectionService;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
        this.authorizationService = authorizationService;
    }

    @GetMapping("/fraud/groups/{groupId}")
    public ResponseEntity<List<FraudEventResponse>> groupFraudEvents(@PathVariable Long groupId,
                                                                     @AuthenticationPrincipal UserPrincipal principal) {
        authorizationService.requireAdminAccess(groupId, principal);
        return ResponseEntity.ok(fraudDetectionService.getGroupFraudEvents(groupId));
    }

    @GetMapping("/fraud/events")
    public ResponseEntity<List<FraudEventResponse>> allFraudEvents(@AuthenticationPrincipal UserPrincipal principal) {
        if (principal.getPlatformRole() != PlatformRole.ADMIN) {
            throw new ForbiddenException("Platform ADMIN role required");
        }
        return ResponseEntity.ok(fraudDetectionService.getAllFraudEvents());
    }

    @PatchMapping("/fraud/events/{eventId}/review")
    public ResponseEntity<FraudEventResponse> reviewFraudEvent(@PathVariable Long eventId,
                                                               @Valid @RequestBody ReviewFraudEventRequest request,
                                                               @AuthenticationPrincipal UserPrincipal principal) {
        if (principal.getPlatformRole() != PlatformRole.ADMIN) {
            throw new ForbiddenException("Platform ADMIN role required for global fraud review");
        }
        return ResponseEntity.ok(fraudDetectionService.reviewEvent(eventId, principal.getId(), request));
    }

    @GetMapping("/audit/groups/{groupId}")
    public ResponseEntity<Page<AuditLogResponse>> groupAuditLogs(@PathVariable Long groupId,
                                                                 @PageableDefault(size = 25) Pageable pageable,
                                                                 @AuthenticationPrincipal UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        return ResponseEntity.ok(auditLogService.getGroupAuditLogs(groupId, pageable));
    }

    @GetMapping("/notifications")
    public ResponseEntity<List<NotificationResponse>> myNotifications(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(notificationService.getForUser(principal.getId()));
    }

    @PatchMapping("/notifications/{id}/read")
    public ResponseEntity<Void> markRead(@PathVariable Long id,
                                         @AuthenticationPrincipal UserPrincipal principal) {
        notificationService.markRead(id, principal.getId());
        return ResponseEntity.noContent().build();
    }
}
