package com.splitgraph.security;

import com.splitgraph.exception.ForbiddenException;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.model.GroupMember;
import com.splitgraph.model.GroupRole;
import com.splitgraph.model.PlatformRole;
import com.splitgraph.repository.ExpenseGroupRepository;
import com.splitgraph.repository.GroupMemberRepository;
import com.splitgraph.service.AuditLogService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Enforces group-level RBAC (OWNER, ADMIN, MEMBER, VIEWER) and platform-admin access checks.
 */
@Service
public class GroupAuthorizationService {

    private final ExpenseGroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final AuditLogService auditLogService;

    public GroupAuthorizationService(ExpenseGroupRepository groupRepository,
                                     GroupMemberRepository groupMemberRepository,
                                     AuditLogService auditLogService) {
        this.groupRepository = groupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional
    public GroupRole requireMembership(Long groupId, UserPrincipal principal) {
        if (!groupRepository.existsById(groupId)) {
            throw new ResourceNotFoundException("Group not found with id: " + groupId);
        }

        GroupMember member = groupMemberRepository.findByIdGroupIdAndIdUserId(groupId, principal.getId())
                .orElse(null);

        if (member != null) {
            return member.getRole();
        }
        if (principal.getPlatformRole() == PlatformRole.ADMIN) {
            return GroupRole.ADMIN;
        }

        auditLogService.log(
                principal.getId(),
                principal.getEmail(),
                groupId,
                "UNAUTHORIZED_GROUP_ACCESS",
                "ExpenseGroup",
                String.valueOf(groupId),
                "Blocked unauthorized access attempt to group " + groupId,
                null,
                null
        );
        throw new ForbiddenException("You are not a member of group " + groupId);
    }

    @Transactional
    public GroupRole requireWriteAccess(Long groupId, UserPrincipal principal) {
        GroupRole role = requireMembership(groupId, principal);
        if (!role.canWriteExpenses()) {
            auditLogService.log(
                    principal.getId(),
                    principal.getEmail(),
                    groupId,
                    "INSUFFICIENT_GROUP_ROLE",
                    "ExpenseGroup",
                    String.valueOf(groupId),
                    "Blocked write operation for role " + role,
                    null,
                    null
            );
            throw new ForbiddenException("Role " + role + " has read-only access in this group");
        }
        return role;
    }

    @Transactional
    public GroupRole requireAdminAccess(Long groupId, UserPrincipal principal) {
        GroupRole role = requireMembership(groupId, principal);
        if (!role.canManageGroup()) {
            auditLogService.log(
                    principal.getId(),
                    principal.getEmail(),
                    groupId,
                    "INSUFFICIENT_ADMIN_ROLE",
                    "ExpenseGroup",
                    String.valueOf(groupId),
                    "Blocked admin operation for role " + role,
                    null,
                    null
            );
            throw new ForbiddenException("OWNER or ADMIN role required for this operation");
        }
        return role;
    }

    public boolean isMember(Long groupId, Long userId) {
        return groupMemberRepository.existsByIdGroupIdAndIdUserId(groupId, userId);
    }
}
