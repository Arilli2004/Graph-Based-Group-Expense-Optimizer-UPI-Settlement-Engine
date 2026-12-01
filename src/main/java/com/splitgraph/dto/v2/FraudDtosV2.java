package com.splitgraph.dto.v2;

import com.splitgraph.model.FraudEventStatus;
import com.splitgraph.model.RiskLevel;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class FraudDtosV2 {

    private FraudDtosV2() {
    }

    public record FraudEventResponse(
            Long id,
            Long groupId,
            Long actorId,
            String eventType,
            int riskScore,
            RiskLevel riskLevel,
            FraudEventStatus status,
            String title,
            String description,
            String entityType,
            Long entityId,
            List<String> signals,
            Long reviewedById,
            String resolutionNotes,
            Instant createdAt,
            Instant reviewedAt
    ) {
    }

    public record ReviewFraudEventRequest(
            @NotNull(message = "Status is required")
            FraudEventStatus status,

            @Size(max = 500)
            String resolutionNotes
    ) {
    }
}
