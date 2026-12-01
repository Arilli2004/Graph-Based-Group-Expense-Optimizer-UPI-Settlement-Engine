package com.splitgraph.dto.v2;

import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.SplitType;

import java.util.List;
import java.util.Map;

public record SimulationRequest(
        SettlementStrategyType strategy,
        List<TempMember> addedMembers,
        List<Long> removedMemberIds,
        List<TempExpense> addedExpenses,
        List<Long> removedExpenseIds,
        List<ModifiedExpense> modifiedExpenses,
        List<SimulatedPayment> simulatedPayments
) {
    public record TempMember(String name, String upiId) {
    }

    public record TempExpense(
            String description,
            long amountPaise,
            Long paidByUserId,
            SplitType splitType,
            List<Long> participantUserIds,
            Map<Long, Long> exactSplitsPaise
    ) {
    }

    public record ModifiedExpense(Long expenseId, long newAmountPaise) {
    }

    public record SimulatedPayment(Long fromUserId, Long toUserId, long amountPaise) {
    }
}
