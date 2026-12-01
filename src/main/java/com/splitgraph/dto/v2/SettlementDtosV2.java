package com.splitgraph.dto.v2;

import com.splitgraph.dto.UserDto;
import com.splitgraph.model.PaymentStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class SettlementDtosV2 {

    private SettlementDtosV2() {
    }

    public record InitiateSettlementRequest(
            @Size(max = 120)
            String idempotencyKey
    ) {
    }

    public record ReportPaymentRequest(
            @NotBlank(message = "UPI payment reference / UTR is required")
            @Size(min = 4, max = 120, message = "Payment reference must be 4-120 characters")
            String paymentReference,

            @NotBlank(message = "Idempotency key is required")
            @Size(max = 120)
            String idempotencyKey,

            @Size(max = 500)
            String notes
    ) {
    }

    public record ConfirmPaymentRequest(
            @NotBlank(message = "Idempotency key is required")
            @Size(max = 120)
            String idempotencyKey,

            @Size(max = 500)
            String notes
    ) {
    }

    public record DisputePaymentRequest(
            @NotBlank(message = "Dispute reason is required")
            @Size(max = 500)
            String reason,

            @NotBlank(message = "Idempotency key is required")
            @Size(max = 120)
            String idempotencyKey
    ) {
    }

    public record PaymentHistoryDto(
            Long id,
            Long submittedById,
            String submittedByName,
            long amountPaise,
            PaymentStatus status,
            String upiReferenceId,
            String idempotencyKey,
            String notes,
            Instant createdAt
    ) {
    }

    public record SettlementDetailV2Dto(
            Long id,
            Long planId,
            Long groupId,
            String groupName,
            UserDto payer,
            UserDto receiver,
            long amountPaise,
            double amountRupees,
            PaymentStatus status,
            String upiDeepLink,
            String paymentReference,
            String disputeReason,
            Instant initiatedAt,
            Instant reportedAt,
            Instant confirmedAt,
            List<PaymentHistoryDto> paymentHistory,
            Instant createdAt
    ) {
    }
}
