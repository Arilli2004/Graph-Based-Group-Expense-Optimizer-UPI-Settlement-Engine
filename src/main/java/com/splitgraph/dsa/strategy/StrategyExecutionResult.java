package com.splitgraph.dsa.strategy;

import com.splitgraph.model.SettlementStrategyType;

import java.util.List;

public record StrategyExecutionResult(
        SettlementStrategyType strategy,
        List<PaiseTransfer> transfers,
        int iterations,
        long executionTimeNanos,
        boolean exactOptimal,
        List<AlgorithmStep> steps
) {
}
