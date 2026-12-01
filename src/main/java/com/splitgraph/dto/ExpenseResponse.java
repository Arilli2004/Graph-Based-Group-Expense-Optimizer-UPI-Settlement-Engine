package com.splitgraph.dto;

import com.splitgraph.model.Expense;
import com.splitgraph.model.SplitType;

import java.time.Instant;
import java.util.List;

public record ExpenseResponse(
        Long id,
        String description,
        double amount,
        UserDto paidBy,
        SplitType splitType,
        List<ExpenseSplitDto> splits,
        Instant createdAt
) {
    public record ExpenseSplitDto(UserDto user, double owedAmount) {
    }

    public static ExpenseResponse from(Expense expense) {
        List<ExpenseSplitDto> splitDtos = expense.getSplits().entrySet().stream()
                .map(entry -> new ExpenseSplitDto(UserDto.from(entry.getKey()), entry.getValue()))
                .toList();
        return new ExpenseResponse(
                expense.getId(),
                expense.getDescription(),
                expense.getAmount(),
                UserDto.from(expense.getPaidBy()),
                expense.getSplitType(),
                splitDtos,
                expense.getCreatedAt()
        );
    }
}
