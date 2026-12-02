package com.splitgraph.dto.v2;

import com.splitgraph.dsa.benchmark.StrategyBenchmarkDto;
import com.splitgraph.dsa.strategy.AlgorithmStep;
import com.splitgraph.dto.DebtCycleDto;
import com.splitgraph.dto.UserDto;
import com.splitgraph.model.PaymentStatus;
import com.splitgraph.model.SettlementStrategyType;

import java.time.Instant;
import java.util.List;

public final class OptimizationDtosV2 {

    private OptimizationDtosV2() {
    }

    public record RunOptimizationRequest(
            SettlementStrategyType strategy,
            Boolean persistPlan,
            Boolean includeBenchmarks
    ) {
    }

    public record GraphEdgeV2Dto(
            UserDto from,
            UserDto to,
            long amountPaise,
            double amountRupees
    ) {
    }

    public record BalanceV2Dto(
            UserDto user,
            long netBalancePaise,
            double netBalanceRupees,
            String status
    ) {
    }

    public record SettlementItemV2Dto(
            Long settlementId,
            UserDto from,
            UserDto to,
            long amountPaise,
            double amountRupees,
            PaymentStatus status,
            String upiLink,
            String paymentReference
    ) {
    }

    public record OptimizationPlanResponse(
            Long planId,
            Long groupId,
            String groupName,
            SettlementStrategyType strategy,
            boolean exactOptimal,
            long executionTimeNanos,
            double executionTimeMs,
            int iterations,
            int rawEdgeCount,
            int minimizedCount,
            int transactionsSaved,
            long totalVolumePaise,
            double totalVolumeRupees,
            List<GraphEdgeV2Dto> rawDebtEdges,
            List<DebtCycleDto> detectedCycles,
            List<BalanceV2Dto> netBalances,
            List<SettlementItemV2Dto> settlements,
            List<AlgorithmStep> executionSteps,
            List<StrategyBenchmarkDto> benchmarks,
            Instant createdAt
    ) {
    }

    public record CycleReportResponse(
            Long groupId,
            int cycleCount,
            long totalCycleBottleneckPaise,
            List<DebtCycleDto> cycles
    ) {
    }
}
