package com.splitgraph.dto.v2;

import com.splitgraph.model.ExpenseCategory;
import com.splitgraph.model.ReceiptStatus;
import com.splitgraph.model.SplitType;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public final class AiDtosV2 {

    private AiDtosV2() {
    }

    public record ReceiptItemDto(
            Long id,
            String itemName,
            double quantity,
            long unitPricePaise,
            long lineTotalPaise
    ) {
    }

    public record ReceiptScanResponse(
            Long id,
            Long groupId,
            Long uploadedById,
            String originalFilename,
            String merchantName,
            String purchaseDate,
            Long subtotalPaise,
            Long taxPaise,
            Long totalPaise,
            Double ocrConfidence,
            ReceiptStatus status,
            List<String> validationWarnings,
            List<ReceiptItemDto> items,
            Long approvedExpenseId,
            Instant createdAt
    ) {
    }

    public record ApproveReceiptRequest(
            @NotBlank @Size(max = 200) String description,
            @NotNull @Min(1) Long amountPaise,
            @NotNull Long paidByUserId,
            @NotNull SplitType splitType,
            ExpenseCategory category,
            List<Long> participantUserIds,
            Map<Long, Long> exactSplitsPaise
    ) {
    }

    public record AssistantChatRequest(
            @NotNull Long groupId,
            Long conversationId,
            @NotBlank @Size(max = 1000) String question
    ) {
    }

    public record ChatMessageDto(
            Long id,
            String role,
            String content,
            String structuredDataJson,
            String toolsUsed,
            Instant createdAt
    ) {
    }

    public record AssistantChatResponse(
            Long conversationId,
            Long groupId,
            String answer,
            List<String> toolsUsed,
            Map<String, Object> verifiedData,
            String providerMode,
            List<ChatMessageDto> history
    ) {
    }
}
