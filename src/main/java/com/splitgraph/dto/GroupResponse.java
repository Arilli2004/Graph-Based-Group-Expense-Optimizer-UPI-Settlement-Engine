package com.splitgraph.dto;

import com.splitgraph.model.ExpenseGroup;

import java.time.Instant;
import java.util.List;

public record GroupResponse(
        Long id,
        String groupName,
        List<UserDto> members,
        long expenseCount,
        Instant createdAt
) {
    public static GroupResponse from(ExpenseGroup group, long expenseCount) {
        List<UserDto> memberDtos = group.getMembers().stream()
                .map(UserDto::from)
                .toList();
        return new GroupResponse(
                group.getId(),
                group.getGroupName(),
                memberDtos,
                expenseCount,
                group.getCreatedAt()
        );
    }
}
