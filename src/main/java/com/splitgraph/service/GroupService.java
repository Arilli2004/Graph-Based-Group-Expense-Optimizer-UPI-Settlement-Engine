package com.splitgraph.service;

import com.splitgraph.dto.CreateGroupRequest;
import com.splitgraph.dto.CreateMemberRequest;
import com.splitgraph.dto.GroupResponse;
import com.splitgraph.exception.BadRequestException;
import com.splitgraph.exception.ConflictException;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.User;
import com.splitgraph.repository.ExpenseGroupRepository;
import com.splitgraph.repository.ExpenseRepository;
import com.splitgraph.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Manages expense groups and group member enrollment.
 */
@Service
public class GroupService {

    private final ExpenseGroupRepository groupRepository;
    private final UserRepository userRepository;
    private final ExpenseRepository expenseRepository;

    public GroupService(ExpenseGroupRepository groupRepository,
                        UserRepository userRepository,
                        ExpenseRepository expenseRepository) {
        this.groupRepository = groupRepository;
        this.userRepository = userRepository;
        this.expenseRepository = expenseRepository;
    }

    @Transactional
    public GroupResponse createGroup(CreateGroupRequest request) {
        String trimmedName = request.groupName().trim();
        if (trimmedName.isEmpty()) {
            throw new BadRequestException("Group name must not be blank");
        }
        ExpenseGroup saved = groupRepository.save(new ExpenseGroup(trimmedName));
        return GroupResponse.from(saved, 0L);
    }

    @Transactional(readOnly = true)
    public List<GroupResponse> getAllGroups() {
        return groupRepository.findAllWithMembers().stream()
                .map(group -> GroupResponse.from(group, expenseRepository.countByGroupId(group.getId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public GroupResponse getGroup(Long groupId) {
        ExpenseGroup group = findGroupWithMembersOrThrow(groupId);
        long expenseCount = expenseRepository.countByGroupId(groupId);
        return GroupResponse.from(group, expenseCount);
    }

    @Transactional
    public GroupResponse addMember(Long groupId, CreateMemberRequest request) {
        ExpenseGroup group = findGroupWithMembersOrThrow(groupId);
        String normalizedUpi = request.upiId().trim().toLowerCase();
        String trimmedName = request.name().trim();
        String trimmedEmail = request.email() != null && !request.email().isBlank()
                ? request.email().trim().toLowerCase()
                : null;

        boolean alreadyInGroup = group.getMembers().stream()
                .anyMatch(member -> member.getUpiId().equalsIgnoreCase(normalizedUpi));
        if (alreadyInGroup) {
            throw new ConflictException("A member with UPI ID '" + normalizedUpi + "' is already in this group");
        }

        User user = userRepository.findByUpiIdIgnoreCase(normalizedUpi)
                .map(existing -> {
                    existing.setName(trimmedName);
                    if (trimmedEmail != null) {
                        existing.setEmail(trimmedEmail);
                    }
                    return userRepository.save(existing);
                })
                .orElseGet(() -> userRepository.save(new User(trimmedName, trimmedEmail, normalizedUpi)));

        group.addMember(user);
        ExpenseGroup saved = groupRepository.save(group);
        long expenseCount = expenseRepository.countByGroupId(groupId);
        return GroupResponse.from(saved, expenseCount);
    }

    public ExpenseGroup findGroupWithMembersOrThrow(Long groupId) {
        return groupRepository.findByIdWithMembers(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found with id: " + groupId));
    }
}
