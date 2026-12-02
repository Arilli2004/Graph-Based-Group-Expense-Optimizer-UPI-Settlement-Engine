package com.splitgraph.dsa.engine;

import com.splitgraph.dsa.benchmark.StrategyBenchmarkDto;
import com.splitgraph.dsa.graph.PaiseDebtEdge;
import com.splitgraph.dsa.strategy.AlgorithmStep;
import com.splitgraph.dsa.strategy.PaiseTransfer;
import com.splitgraph.dto.DebtCycleDto;
import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.User;

import java.util.List;
import java.util.Map;

public record OptimizationResultV2(
        SettlementStrategyType strategy,
        boolean exactOptimal,
        long executionTimeNanos,
        int iterations,
        long totalVolumePaise,
        Map<User, Long> netBalancesPaise,
        List<PaiseDebtEdge> rawDebtEdges,
        List<DebtCycleDto> detectedCycles,
        List<PaiseTransfer> transfers,
        List<AlgorithmStep> executionSteps,
        List<StrategyBenchmarkDto> benchmarks
) {
}
