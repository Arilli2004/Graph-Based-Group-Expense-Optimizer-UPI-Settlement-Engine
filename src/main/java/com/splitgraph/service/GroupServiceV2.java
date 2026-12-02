package com.splitgraph.service;

import com.splitgraph.dto.v2.GroupDtosV2.AddMemberV2Request;
import com.splitgraph.dto.v2.GroupDtosV2.CreateGroupV2Request;
import com.splitgraph.dto.v2.GroupDtosV2.GroupDetailV2Response;
import com.splitgraph.dto.v2.GroupDtosV2.GroupMemberDto;
import com.splitgraph.dto.v2.GroupDtosV2.UpdateMemberRoleRequest;
import com.splitgraph.exception.BadRequestException;
import com.splitgraph.exception.ConflictException;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.GroupMember;
import com.splitgraph.model.GroupRole;
import com.splitgraph.model.PaymentStatus;
import com.splitgraph.model.PlatformRole;
import com.splitgraph.model.User;
import com.splitgraph.repository.ExpenseGroupRepository;
import com.splitgraph.repository.ExpenseRepository;
import com.splitgraph.repository.GroupMemberRepository;
import com.splitgraph.repository.SettlementRepository;
import com.splitgraph.repository.UserRepository;
import com.splitgraph.security.GroupAuthorizationService;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.util.MoneyUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class GroupServiceV2 {

    private final ExpenseGroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final UserRepository userRepository;
    private final ExpenseRepository expenseRepository;
    private final SettlementRepository settlementRepository;
    private final GroupAuthorizationService authorizationService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    public GroupServiceV2(ExpenseGroupRepository groupRepository,
                          GroupMemberRepository groupMemberRepository,
                          UserRepository userRepository,
                          ExpenseRepository expenseRepository,
                          SettlementRepository settlementRepository,
                          GroupAuthorizationService authorizationService,
                          AuditLogService auditLogService,
                          NotificationService notificationService) {
        this.groupRepository = groupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.userRepository = userRepository;
        this.expenseRepository = expenseRepository;
        this.settlementRepository = settlementRepository;
        this.authorizationService = authorizationService;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
    }

    @Transactional
    public GroupDetailV2Response createGroup(CreateGroupV2Request request, UserPrincipal principal) {
        String name = request.groupName().trim();
        if (name.isEmpty()) {
            throw new BadRequestException("Group name must not be blank");
        }
        User creator = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        ExpenseGroup group = new ExpenseGroup(name,
                request.description() != null ? request.description().trim() : null,
                creator.getId());
        group = groupRepository.save(group);

        GroupMember ownerMembership = new GroupMember(group, creator, GroupRole.OWNER);
        groupMemberRepository.save(ownerMembership);

        auditLogService.log(creator.getId(), creator.getEmail(), group.getId(),
                "GROUP_CREATED", "ExpenseGroup", String.valueOf(group.getId()),
                "Created group '" + name + "'", null, null);

        return getGroupDetail(group.getId(), principal);
    }

    @Transactional(readOnly = true)
    public List<GroupDetailV2Response> listMyGroups(UserPrincipal principal) {
        List<ExpenseGroup> groups = principal.getPlatformRole() == PlatformRole.ADMIN
                ? groupRepository.findAllWithMembers()
                : groupRepository.findAllByMemberIdWithMembers(principal.getId());

        return groups.stream()
                .map(g -> buildGroupDetail(g, resolveRole(g.getId(), principal)))
                .toList();
    }

    @Transactional
    public GroupDetailV2Response getGroupDetail(Long groupId, UserPrincipal principal) {
        GroupRole role = authorizationService.requireMembership(groupId, principal);
        ExpenseGroup group = groupRepository.findByIdWithMembers(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));
        return buildGroupDetail(group, role);
    }

    @Transactional
    public GroupDetailV2Response addMember(Long groupId, AddMemberV2Request request, UserPrincipal principal) {
        authorizationService.requireAdminAccess(groupId, principal);
        ExpenseGroup group = groupRepository.findByIdWithMembers(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));

        String normalizedUpi = request.upiId().trim().toLowerCase();
        String trimmedName = request.name().trim();
        String trimmedEmail = request.email() != null && !request.email().isBlank()
                ? request.email().trim().toLowerCase()
                : null;

        User user = userRepository.findByUpiIdIgnoreCase(normalizedUpi)
                .orElseGet(() -> {
                    if (trimmedEmail != null) {
                        return userRepository.findByEmailIgnoreCase(trimmedEmail).orElse(null);
                    }
                    return null;
                });

        if (user == null) {
            user = userRepository.save(new User(trimmedName, trimmedEmail, normalizedUpi));
        }

        if (groupMemberRepository.existsByIdGroupIdAndIdUserId(groupId, user.getId())) {
            throw new ConflictException("User '" + user.getName() + "' is already a member of this group");
        }

        GroupRole assignedRole = request.role() != null ? request.role() : GroupRole.MEMBER;
        if (assignedRole == GroupRole.OWNER) {
            assignedRole = GroupRole.ADMIN;
        }
        groupMemberRepository.save(new GroupMember(group, user, assignedRole));

        auditLogService.log(principal.getId(), principal.getEmail(), groupId,
                "MEMBER_ADDED", "GroupMember", String.valueOf(user.getId()),
                "Added " + user.getName() + " (" + assignedRole + ") to group", null, null);

        notificationService.broadcastGroupEvent(
                group, principal.getId(), "MEMBER_ADDED",
                "New Group Member",
                user.getName() + " joined " + group.getGroupName() + " as " + assignedRole,
                Map.of("userId", user.getId(), "role", assignedRole.name())
        );

        ExpenseGroup refreshed = groupRepository.findByIdWithMembers(groupId).orElse(group);
        return buildGroupDetail(refreshed, resolveRole(groupId, principal));
    }

    @Transactional
    public GroupDetailV2Response updateMemberRole(Long groupId, Long targetUserId,
                                                  UpdateMemberRoleRequest request, UserPrincipal principal) {
        authorizationService.requireAdminAccess(groupId, principal);
        GroupMember membership = groupMemberRepository.findByIdGroupIdAndIdUserId(groupId, targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Member not found in group"));

        if (membership.getRole() == GroupRole.OWNER && request.role() != GroupRole.OWNER) {
            throw new BadRequestException("Cannot demote group OWNER");
        }
        membership.setRole(request.role());
        groupMemberRepository.save(membership);

        auditLogService.log(principal.getId(), principal.getEmail(), groupId,
                "MEMBER_ROLE_UPDATED", "GroupMember", String.valueOf(targetUserId),
                "Updated role to " + request.role(), null, null);

        return getGroupDetail(groupId, principal);
    }

    private GroupRole resolveRole(Long groupId, UserPrincipal principal) {
        return groupMemberRepository.findByIdGroupIdAndIdUserId(groupId, principal.getId())
                .map(GroupMember::getRole)
                .orElse(GroupRole.ADMIN);
    }

    private GroupDetailV2Response buildGroupDetail(ExpenseGroup group, GroupRole role) {
        List<GroupMemberDto> memberDtos = groupMemberRepository.findByGroupIdWithUser(group.getId()).stream()
                .map(gm -> new GroupMemberDto(
                        gm.getUser().getId(),
                        gm.getUser().getName(),
                        gm.getUser().getEmail(),
                        gm.getUser().getUpiId(),
                        gm.getRole(),
                        gm.getJoinedAt()
                ))
                .toList();

        long totalSpendPaise = expenseRepository.sumActiveAmountPaiseByGroupId(group.getId());
        long expenseCount = expenseRepository.countByGroupId(group.getId());
        long pendingSettlements = settlementRepository.countByGroupIdAndStatus(group.getId(), PaymentStatus.PENDING)
                + settlementRepository.countByGroupIdAndStatus(group.getId(), PaymentStatus.INITIATED)
                + settlementRepository.countByGroupIdAndStatus(group.getId(), PaymentStatus.PAYMENT_REPORTED);

        return new GroupDetailV2Response(
                group.getId(),
                group.getGroupName(),
                group.getDescription(),
                group.getCurrency(),
                role,
                totalSpendPaise,
                MoneyUtils.paiseToRupees(totalSpendPaise),
                expenseCount,
                pendingSettlements,
                memberDtos,
                group.getCreatedAt(),
                group.getUpdatedAt()
        );
    }
}
