package com.splitgraph.dto;

import com.splitgraph.model.SplitType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

public record CreateExpenseRequest(
        @NotBlank(message = "Description is required")
        @Size(max = 200, message = "Description must be at most 200 characters")
        String description,

        @NotNull(message = "Amount is required")
        @DecimalMin(value = "0.01", message = "Amount must be greater than zero")
        Double amount,

        @NotNull(message = "Payer user ID is required")
        Long paidByUserId,

        @NotNull(message = "Split type is required (EQUAL or EXACT)")
        SplitType splitType,

        List<Long> participantUserIds,

        Map<Long, Double> exactSplits
) {
}
