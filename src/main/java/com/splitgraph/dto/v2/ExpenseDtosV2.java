package com.splitgraph.dto.v2;

import com.splitgraph.dto.UserDto;
import com.splitgraph.model.ExpenseCategory;
import com.splitgraph.model.ExpenseStatus;
import com.splitgraph.model.SplitType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class ExpenseDtosV2 {

    private ExpenseDtosV2() {
    }

    public record CreateExpenseV2Request(
            @NotBlank(message = "Description is required")
            @Size(max = 200)
            String description,

            @Min(value = 1, message = "Amount must be at least 1 paisa")
            Long amountPaise,

            Double amountRupees,

            @NotNull(message = "Payer user ID is required")
            Long paidByUserId,

            @NotNull(message = "Split type is required")
            SplitType splitType,

            ExpenseCategory category,

            @Size(max = 500)
            String notes,

            List<Long> participantUserIds,

            Map<Long, Long> exactSplitsPaise
    ) {
    }

    public record UpdateExpenseV2Request(
            @NotBlank(message = "Description is required")
            @Size(max = 200)
            String description,

            @Min(value = 1, message = "Amount must be at least 1 paisa")
            Long amountPaise,

            @NotNull(message = "Payer user ID is required")
            Long paidByUserId,

            @NotNull(message = "Split type is required")
            SplitType splitType,

            ExpenseCategory category,

            @Size(max = 500)
            String notes,

            List<Long> participantUserIds,

            Map<Long, Long> exactSplitsPaise
    ) {
    }

    public record ExpenseSplitV2Dto(
            UserDto user,
            long owedPaise,
            double owedRupees
    ) {
    }

    public record ExpenseV2Response(
            Long id,
            Long groupId,
            String description,
            long amountPaise,
            double amountRupees,
            UserDto paidBy,
            SplitType splitType,
            ExpenseCategory category,
            ExpenseStatus status,
            String notes,
            Long receiptId,
            List<ExpenseSplitV2Dto> splits,
            Instant createdAt,
            Instant updatedAt
    ) {
    }
}
