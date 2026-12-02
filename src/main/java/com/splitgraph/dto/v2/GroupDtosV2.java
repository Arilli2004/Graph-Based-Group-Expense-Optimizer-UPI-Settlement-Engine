package com.splitgraph.dto.v2;

import com.splitgraph.model.GroupRole;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class GroupDtosV2 {

    private GroupDtosV2() {
    }

    public record CreateGroupV2Request(
            @NotBlank(message = "Group name is required")
            @Size(max = 120)
            String groupName,

            @Size(max = 400)
            String description
    ) {
    }

    public record AddMemberV2Request(
            @NotBlank(message = "Name is required")
            @Size(max = 100)
            String name,

            @Email(message = "Valid email is required")
            @Size(max = 150)
            String email,

            @NotBlank(message = "UPI ID is required")
            @Pattern(regexp = "^[a-zA-Z0-9.\\-_]{2,}@[a-zA-Z0-9]{2,}$", message = "Invalid UPI ID format")
            String upiId,

            GroupRole role
    ) {
    }

    public record UpdateMemberRoleRequest(
            @NotNull(message = "Role is required")
            GroupRole role
    ) {
    }

    public record GroupMemberDto(
            Long userId,
            String name,
            String email,
            String upiId,
            GroupRole role,
            Instant joinedAt
    ) {
    }

    public record GroupDetailV2Response(
            Long id,
            String groupName,
            String description,
            String currency,
            GroupRole currentUserRole,
            long totalSpendPaise,
            double totalSpendRupees,
            long expenseCount,
            long pendingSettlementCount,
            List<GroupMemberDto> members,
            Instant createdAt,
            Instant updatedAt
    ) {
    }
}
