package com.splitgraph.dto.v2;

import com.splitgraph.dsa.benchmark.StrategyBenchmarkDto;
import com.splitgraph.dto.UserDto;
import com.splitgraph.model.SettlementStrategyType;

import java.util.List;

public record SimulationResponse(
        Long groupId,
        SettlementStrategyType strategy,
        SnapshotSummary baseline,
        SnapshotSummary simulated,
        int transferDelta,
        long volumeDeltaPaise
) {
    public record SimulatedBalance(UserDto user, long netBalancePaise, double netBalanceRupees) {
    }

    public record SimulatedTransfer(
            UserDto from,
            UserDto to,
            long amountPaise,
            double amountRupees,
            String upiLink
    ) {
    }

    public record SnapshotSummary(
            int rawEdgeCount,
            int minimizedTransferCount,
            int cycleCount,
            long totalVolumePaise,
            List<SimulatedBalance> balances,
            List<SimulatedTransfer> transfers,
            List<StrategyBenchmarkDto> benchmarks
    ) {
    }
}
