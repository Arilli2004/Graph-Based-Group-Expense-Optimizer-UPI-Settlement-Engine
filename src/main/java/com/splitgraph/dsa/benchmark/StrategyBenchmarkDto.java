package com.splitgraph.dsa.benchmark;

import com.splitgraph.model.SettlementStrategyType;

public record StrategyBenchmarkDto(
        SettlementStrategyType strategy,
        boolean supported,
        boolean exactOptimal,
        int transactionCount,
        int iterations,
        int inputNodeCount,
        long executionTimeNanos,
        double executionTimeMs,
        String note
) {
}
