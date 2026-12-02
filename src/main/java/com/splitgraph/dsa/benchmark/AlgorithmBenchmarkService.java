package com.splitgraph.dsa.benchmark;

import com.splitgraph.dsa.strategy.BitmaskSettlementStrategy;
import com.splitgraph.dsa.strategy.ExactSettlementStrategy;
import com.splitgraph.dsa.strategy.GreedySettlementStrategy;
import com.splitgraph.dsa.strategy.SettlementStrategy;
import com.splitgraph.dsa.strategy.StrategyExecutionResult;
import com.splitgraph.exception.BadRequestException;
import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.User;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Benchmarks all available settlement strategies on identical net balances using real wall-clock
 * {@link System#nanoTime()} measurements.
 */
@Service
public class AlgorithmBenchmarkService {

    private final Map<SettlementStrategyType, SettlementStrategy> strategies = Map.of(
            SettlementStrategyType.GREEDY, new GreedySettlementStrategy(),
            SettlementStrategyType.EXACT, new ExactSettlementStrategy(),
            SettlementStrategyType.BITMASK, new BitmaskSettlementStrategy()
    );

    public SettlementStrategy getStrategy(SettlementStrategyType type) {
        return strategies.getOrDefault(type != null ? type : SettlementStrategyType.GREEDY,
                strategies.get(SettlementStrategyType.GREEDY));
    }

    public List<StrategyBenchmarkDto> benchmarkAll(Map<User, Long> netBalancesPaise, Comparator<User> userOrder) {
        int nonZeroCount = (int) netBalancesPaise.values().stream().filter(v -> v != null && v != 0L).count();
        List<StrategyBenchmarkDto> results = new ArrayList<>();

        for (SettlementStrategyType type : List.of(
                SettlementStrategyType.GREEDY,
                SettlementStrategyType.EXACT,
                SettlementStrategyType.BITMASK)) {
            SettlementStrategy strategy = strategies.get(type);
            try {
                StrategyExecutionResult res = strategy.settle(netBalancesPaise, userOrder);
                double ms = Math.round((res.executionTimeNanos() / 1_000_000.0) * 1000.0) / 1000.0;
                results.add(new StrategyBenchmarkDto(
                        type,
                        true,
                        res.exactOptimal(),
                        res.transfers().size(),
                        res.iterations(),
                        nonZeroCount,
                        res.executionTimeNanos(),
                        ms,
                        res.exactOptimal() ? "Exact global minimum" : "O(N log N) dual-heap heuristic"
                ));
            } catch (BadRequestException ex) {
                results.add(new StrategyBenchmarkDto(
                        type,
                        false,
                        strategy.isExactOptimal(),
                        0,
                        0,
                        nonZeroCount,
                        0L,
                        0.0,
                        ex.getMessage()
                ));
            }
        }
        return results;
    }
}
