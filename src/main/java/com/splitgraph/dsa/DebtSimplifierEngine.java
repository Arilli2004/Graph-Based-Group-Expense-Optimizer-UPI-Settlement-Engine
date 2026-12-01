package com.splitgraph.dsa;

import com.splitgraph.dsa.benchmark.AlgorithmBenchmarkService;
import com.splitgraph.dsa.benchmark.StrategyBenchmarkDto;
import com.splitgraph.dsa.engine.OptimizationResultV2;
import com.splitgraph.dsa.graph.CycleDetector;
import com.splitgraph.dsa.graph.PaiseDebtEdge;
import com.splitgraph.dsa.strategy.AlgorithmStep;
import com.splitgraph.dsa.strategy.PaiseTransfer;
import com.splitgraph.dsa.strategy.SettlementStepType;
import com.splitgraph.dsa.strategy.SettlementStrategy;
import com.splitgraph.dsa.strategy.StrategyExecutionResult;
import com.splitgraph.dto.DebtCycleDto;
import com.splitgraph.dto.DebtEdgeDto;
import com.splitgraph.dto.MemberBalanceDto;
import com.splitgraph.dto.SimplifyResponse;
import com.splitgraph.dto.TransactionDto;
import com.splitgraph.dto.UserDto;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseStatus;
import com.splitgraph.model.PaymentStatus;
import com.splitgraph.model.Settlement;
import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.User;
import com.splitgraph.util.MoneyUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Core graph-based debt simplification engine implemented from scratch without external graph libraries.
 *
 * <p>V2 executes all internal balance aggregation, cycle detection, and settlement optimization
 * strictly in integer paise ({@code long}) while preserving V1 compatibility methods.
 */
@Component
public class DebtSimplifierEngine {

    private final CycleDetector cycleDetector = new CycleDetector();
    private final AlgorithmBenchmarkService benchmarkService;

    public DebtSimplifierEngine() {
        this.benchmarkService = new AlgorithmBenchmarkService();
    }

    @Autowired
    public DebtSimplifierEngine(AlgorithmBenchmarkService benchmarkService) {
        this.benchmarkService = benchmarkService;
    }

    /**
     * V1-compatible simplification entrypoint (defaults to GREEDY dual-heap strategy).
     */
    public SimplifyResponse simplify(Long groupId, String groupName,
                                     Collection<User> members, List<Expense> expenses) {
        OptimizationResultV2 result = optimizeV2(members, expenses, SettlementStrategyType.GREEDY, false);

        List<DebtEdgeDto> rawDebtEdges = result.rawDebtEdges().stream()
                .map(edge -> new DebtEdgeDto(
                        UserDto.from(edge.from()),
                        UserDto.from(edge.to()),
                        MoneyUtils.paiseToRupees(edge.amountPaise())))
                .toList();

        List<TransactionDto> simplifiedTransactions = result.transfers().stream()
                .map(tx -> new TransactionDto(
                        UserDto.from(tx.from()),
                        UserDto.from(tx.to()),
                        MoneyUtils.paiseToRupees(tx.amountPaise()),
                        generateUpiDeepLink(tx.to(), tx.amountPaise(), null)))
                .toList();

        List<MemberBalanceDto> memberBalanceDtos = result.netBalancesPaise().entrySet().stream()
                .sorted(Map.Entry.comparingByKey(userComparator()))
                .map(entry -> {
                    long paise = entry.getValue();
                    String status = paise > 0L ? "CREDITOR" : (paise < 0L ? "DEBTOR" : "SETTLED");
                    return new MemberBalanceDto(UserDto.from(entry.getKey()), MoneyUtils.paiseToRupees(paise), status);
                })
                .toList();

        int rawCount = rawDebtEdges.size();
        int simplifiedCount = simplifiedTransactions.size();
        int saved = Math.max(0, rawCount - simplifiedCount);

        return new SimplifyResponse(
                groupId,
                groupName,
                rawDebtEdges,
                result.detectedCycles(),
                memberBalanceDtos,
                simplifiedTransactions,
                rawCount,
                simplifiedCount,
                saved,
                MoneyUtils.paiseToRupees(result.totalVolumePaise())
        );
    }

    /**
     * V2 integer-paise optimization pipeline with pluggable strategy, full animation steps, and optional benchmarking.
     */
    public OptimizationResultV2 optimizeV2(Collection<User> members,
                                           List<Expense> expenses,
                                           SettlementStrategyType strategyType,
                                           boolean includeBenchmarks) {
        return optimizeV2(members, expenses, List.of(), strategyType, includeBenchmarks);
    }

    /**
     * V2 integer-paise optimization pipeline factoring in already-confirmed settlements so
     * confirmed payments permanently reduce remaining group balances.
     */
    public OptimizationResultV2 optimizeV2(Collection<User> members,
                                           List<Expense> expenses,
                                           List<Settlement> confirmedSettlements,
                                           SettlementStrategyType strategyType,
                                           boolean includeBenchmarks) {
        Set<User> allParticipants = new LinkedHashSet<>(members);
        long totalSpendPaise = 0L;

        List<Expense> activeExpenses = new ArrayList<>();
        for (Expense expense : expenses) {
            if (expense.getStatus() == ExpenseStatus.CANCELLED) {
                continue;
            }
            activeExpenses.add(expense);
            totalSpendPaise += expense.getAmountPaise();
            allParticipants.add(expense.getPaidBy());
            allParticipants.addAll(expense.getPaiseSplits().keySet());
        }

        List<Settlement> validConfirmed = new ArrayList<>();
        if (confirmedSettlements != null) {
            for (Settlement s : confirmedSettlements) {
                if (s.getStatus() == PaymentStatus.CONFIRMED && s.getAmountPaise() > 0L) {
                    validConfirmed.add(s);
                    allParticipants.add(s.getPayer());
                    allParticipants.add(s.getReceiver());
                }
            }
        }

        // Step 1: O(E) integer-paise net balance aggregation (expenses minus confirmed settlements)
        Map<User, Long> netBalancesPaise = computeNetBalancesPaise(allParticipants, activeExpenses, validConfirmed);
        verifyZeroSumInvariant(netBalancesPaise);

        // Step 2: Raw pairwise adjacency graph + DFS circular debt detection
        Map<User, Map<User, Long>> rawAdjacencyPaise =
                buildRawPairwiseAdjacencyPaise(allParticipants, activeExpenses, validConfirmed);
        List<PaiseDebtEdge> rawEdges = extractDebtEdgesPaise(rawAdjacencyPaise);
        List<DebtCycleDto> detectedCycles = cycleDetector.detectCycles(rawAdjacencyPaise, userComparator());

        // Step 3: Strategy execution (bounded exact solvers automatically fall back to O(N log N) GREEDY for large groups)
        SettlementStrategyType requestedType = strategyType != null ? strategyType : SettlementStrategyType.GREEDY;
        SettlementStrategy strategy = benchmarkService.getStrategy(requestedType);
        StrategyExecutionResult strategyResult;
        String fallbackReason = null;
        try {
            strategyResult = strategy.settle(netBalancesPaise, userComparator());
        } catch (com.splitgraph.exception.BadRequestException boundEx) {
            if (requestedType == SettlementStrategyType.GREEDY) {
                throw boundEx;
            }
            fallbackReason = boundEx.getMessage() + " Automatically routed to GREEDY fallback.";
            strategyResult = benchmarkService.getStrategy(SettlementStrategyType.GREEDY)
                    .settle(netBalancesPaise, userComparator());
        }

        // Step 4: Combine initial graph + balance steps with strategy execution steps
        List<AlgorithmStep> allSteps = new ArrayList<>();
        int stepIdx = 1;
        if (fallbackReason != null) {
            allSteps.add(new AlgorithmStep(
                    stepIdx++,
                    SettlementStepType.GRAPH_CONSTRUCTION,
                    "Strategy Guardrail Fallback -> GREEDY",
                    fallbackReason,
                    null, null, null, null, totalSpendPaise
            ));
        }
        allSteps.add(new AlgorithmStep(
                stepIdx++,
                SettlementStepType.GRAPH_CONSTRUCTION,
                "Construct Directed Debt Graph",
                "Built " + rawEdges.size() + " pairwise debt edge(s) across " + allParticipants.size()
                        + " member(s), offset by " + validConfirmed.size() + " confirmed settlement(s), and detected "
                        + detectedCycles.size() + " circular debt cycle(s).",
                null, null, null, null, totalSpendPaise
        ));
        allSteps.add(new AlgorithmStep(
                stepIdx++,
                SettlementStepType.BALANCE_CALCULATION,
                "Aggregate Net Balances (Paise)",
                "Aggregated integer-paise net balances in O(E) time with zero-sum invariant verified.",
                null, null, null, null, 0L
        ));
        for (AlgorithmStep s : strategyResult.steps()) {
            allSteps.add(new AlgorithmStep(
                    stepIdx++,
                    s.phase(),
                    s.title(),
                    s.description(),
                    s.actorFromId(),
                    s.actorFromName(),
                    s.actorToId(),
                    s.actorToName(),
                    s.amountPaise()
            ));
        }

        List<StrategyBenchmarkDto> benchmarks = includeBenchmarks
                ? benchmarkService.benchmarkAll(netBalancesPaise, userComparator())
                : List.of();

        return new OptimizationResultV2(
                strategyResult.strategy(),
                strategyResult.exactOptimal(),
                strategyResult.executionTimeNanos(),
                strategyResult.iterations(),
                totalSpendPaise,
                netBalancesPaise,
                rawEdges,
                detectedCycles,
                strategyResult.transfers(),
                allSteps,
                benchmarks
        );
    }

    /**
     * Exact integer-paise net balance computation in O(E) time.
     */
    public Map<User, Long> computeNetBalancesPaise(Collection<User> participants, List<Expense> expenses) {
        return computeNetBalancesPaise(participants, expenses, List.of());
    }

    public Map<User, Long> computeNetBalancesPaise(Collection<User> participants,
                                                   List<Expense> expenses,
                                                   List<Settlement> confirmedSettlements) {
        Map<User, Long> netBalances = new LinkedHashMap<>();
        List<User> ordered = participants.stream().sorted(userComparator()).toList();
        for (User participant : ordered) {
            netBalances.put(participant, 0L);
        }

        for (Expense expense : expenses) {
            if (expense.getStatus() == ExpenseStatus.CANCELLED) {
                continue;
            }
            User payer = expense.getPaidBy();
            netBalances.putIfAbsent(payer, 0L);

            for (Map.Entry<User, Long> split : expense.getPaiseSplits().entrySet()) {
                User borrower = split.getKey();
                long owedPaise = split.getValue() != null ? split.getValue() : 0L;
                if (owedPaise <= 0L || borrower.equals(payer)) {
                    continue;
                }
                netBalances.merge(borrower, -owedPaise, Long::sum);
                netBalances.merge(payer, owedPaise, Long::sum);
            }
        }

        if (confirmedSettlements != null) {
            for (Settlement s : confirmedSettlements) {
                if (s.getStatus() != PaymentStatus.CONFIRMED || s.getAmountPaise() <= 0L) {
                    continue;
                }
                User payer = s.getPayer();
                User receiver = s.getReceiver();
                if (payer.equals(receiver)) {
                    continue;
                }
                netBalances.putIfAbsent(payer, 0L);
                netBalances.putIfAbsent(receiver, 0L);
                netBalances.merge(payer, s.getAmountPaise(), Long::sum);
                netBalances.merge(receiver, -s.getAmountPaise(), Long::sum);
            }
        }
        return netBalances;
    }

    /**
     * V1-compatible wrapper returning rupee Double balances (derived strictly from exact paise).
     */
    public Map<User, Double> computeNetBalances(Collection<User> participants, List<Expense> expenses) {
        Map<User, Long> paiseMap = computeNetBalancesPaise(participants, expenses);
        Map<User, Double> result = new HashMap<>();
        for (Map.Entry<User, Long> entry : paiseMap.entrySet()) {
            result.put(entry.getKey(), MoneyUtils.paiseToRupees(entry.getValue()));
        }
        return result;
    }

    public Map<User, Map<User, Long>> buildRawPairwiseAdjacencyPaise(Collection<User> participants,
                                                                       List<Expense> expenses) {
        return buildRawPairwiseAdjacencyPaise(participants, expenses, List.of());
    }

    public Map<User, Map<User, Long>> buildRawPairwiseAdjacencyPaise(Collection<User> participants,
                                                                       List<Expense> expenses,
                                                                       List<Settlement> confirmedSettlements) {
        Map<User, Map<User, Long>> grossLedger = new LinkedHashMap<>();
        for (User user : participants) {
            grossLedger.put(user, new LinkedHashMap<>());
        }

        for (Expense expense : expenses) {
            if (expense.getStatus() == ExpenseStatus.CANCELLED) {
                continue;
            }
            User payer = expense.getPaidBy();
            grossLedger.putIfAbsent(payer, new LinkedHashMap<>());
            for (Map.Entry<User, Long> split : expense.getPaiseSplits().entrySet()) {
                User borrower = split.getKey();
                long owedPaise = split.getValue() != null ? split.getValue() : 0L;
                if (owedPaise <= 0L || borrower.equals(payer)) {
                    continue;
                }
                grossLedger.computeIfAbsent(borrower, ignored -> new LinkedHashMap<>())
                        .merge(payer, owedPaise, Long::sum);
            }
        }

        if (confirmedSettlements != null) {
            for (Settlement s : confirmedSettlements) {
                if (s.getStatus() != PaymentStatus.CONFIRMED || s.getAmountPaise() <= 0L) {
                    continue;
                }
                User payer = s.getPayer();
                User receiver = s.getReceiver();
                if (payer.equals(receiver)) {
                    continue;
                }
                grossLedger.computeIfAbsent(receiver, ignored -> new LinkedHashMap<>())
                        .merge(payer, s.getAmountPaise(), Long::sum);
            }
        }

        Map<User, Map<User, Long>> netPairwiseAdjacency = new LinkedHashMap<>();
        List<User> orderedUsers = grossLedger.keySet().stream().sorted(userComparator()).toList();
        for (User user : orderedUsers) {
            netPairwiseAdjacency.put(user, new LinkedHashMap<>());
        }

        for (int i = 0; i < orderedUsers.size(); i++) {
            User u = orderedUsers.get(i);
            for (int j = i + 1; j < orderedUsers.size(); j++) {
                User v = orderedUsers.get(j);
                long uOwesV = grossLedger.getOrDefault(u, Map.of()).getOrDefault(v, 0L);
                long vOwesU = grossLedger.getOrDefault(v, Map.of()).getOrDefault(u, 0L);
                long net = uOwesV - vOwesU;

                if (net > 0L) {
                    netPairwiseAdjacency.get(u).put(v, net);
                } else if (net < 0L) {
                    netPairwiseAdjacency.get(v).put(u, -net);
                }
            }
        }
        return netPairwiseAdjacency;
    }

    /**
     * V1-compatible adjacency builder.
     */
    public Map<User, Map<User, Double>> buildRawPairwiseAdjacency(Collection<User> participants,
                                                                  List<Expense> expenses) {
        Map<User, Map<User, Long>> paiseAdj = buildRawPairwiseAdjacencyPaise(participants, expenses);
        Map<User, Map<User, Double>> doubleAdj = new LinkedHashMap<>();
        for (Map.Entry<User, Map<User, Long>> entry : paiseAdj.entrySet()) {
            Map<User, Double> inner = new LinkedHashMap<>();
            for (Map.Entry<User, Long> edge : entry.getValue().entrySet()) {
                inner.put(edge.getKey(), MoneyUtils.paiseToRupees(edge.getValue()));
            }
            doubleAdj.put(entry.getKey(), inner);
        }
        return doubleAdj;
    }

    /**
     * V1-compatible DFS cycle detector.
     */
    public List<DebtCycleDto> detectCircularDebts(Map<User, Map<User, Double>> adjacencyList) {
        Map<User, Map<User, Long>> paiseAdj = new LinkedHashMap<>();
        for (Map.Entry<User, Map<User, Double>> entry : adjacencyList.entrySet()) {
            Map<User, Long> inner = new LinkedHashMap<>();
            for (Map.Entry<User, Double> edge : entry.getValue().entrySet()) {
                long paise = MoneyUtils.rupeesToPaise(edge.getValue() != null ? edge.getValue() : 0.0);
                if (paise > 0L) {
                    inner.put(edge.getKey(), paise);
                }
            }
            paiseAdj.put(entry.getKey(), inner);
        }
        return cycleDetector.detectCycles(paiseAdj, userComparator());
    }

    /**
     * V1-compatible cash-flow minimizer.
     */
    public List<TransactionDto> minimizeCashFlow(Map<User, Double> netBalances) {
        Map<User, Long> paiseMap = new LinkedHashMap<>();
        for (Map.Entry<User, Double> entry : netBalances.entrySet()) {
            paiseMap.put(entry.getKey(), MoneyUtils.rupeesToPaise(entry.getValue() != null ? entry.getValue() : 0.0));
        }
        StrategyExecutionResult result = benchmarkService.getStrategy(SettlementStrategyType.GREEDY)
                .settle(paiseMap, userComparator());
        return result.transfers().stream()
                .map(tx -> new TransactionDto(
                        UserDto.from(tx.from()),
                        UserDto.from(tx.to()),
                        MoneyUtils.paiseToRupees(tx.amountPaise()),
                        generateUpiDeepLink(tx.to(), tx.amountPaise(), null)))
                .toList();
    }

    /**
     * Generates a standards-compliant UPI deep link from integer paise while preserving valid VPA '@'
     * and URL-encoding receiver display names.
     */
    public String generateUpiDeepLink(User receiver, long amountPaise, String transactionRef) {
        String encodedName = URLEncoder.encode(receiver.getName(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        String formattedAmount = String.format(Locale.US, "%.2f", amountPaise / 100.0);
        StringBuilder link = new StringBuilder("upi://pay?pa=")
                .append(receiver.getUpiId().trim())
                .append("&pn=").append(encodedName)
                .append("&am=").append(formattedAmount)
                .append("&cu=INR");
        if (transactionRef != null && !transactionRef.isBlank()) {
            link.append("&tr=").append(URLEncoder.encode(transactionRef.trim(), StandardCharsets.UTF_8));
        }
        return link.toString();
    }

    /**
     * V1-compatible UPI deep-link generator.
     */
    public String generateUpiDeepLink(User receiver, double amount) {
        return generateUpiDeepLink(receiver, MoneyUtils.rupeesToPaise(amount), null);
    }

    public Comparator<User> userComparator() {
        return Comparator
                .comparing((User u) -> u.getId() != null ? u.getId() : Long.MAX_VALUE)
                .thenComparing(User::getName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(User::getUpiId, String.CASE_INSENSITIVE_ORDER);
    }

    private List<PaiseDebtEdge> extractDebtEdgesPaise(Map<User, Map<User, Long>> adjacencyList) {
        List<PaiseDebtEdge> edges = new ArrayList<>();
        for (Map.Entry<User, Map<User, Long>> fromEntry : adjacencyList.entrySet()) {
            User from = fromEntry.getKey();
            for (Map.Entry<User, Long> toEntry : fromEntry.getValue().entrySet()) {
                long amountPaise = toEntry.getValue();
                if (amountPaise > 0L) {
                    edges.add(new PaiseDebtEdge(from, toEntry.getKey(), amountPaise));
                }
            }
        }
        return edges;
    }

    private void verifyZeroSumInvariant(Map<User, Long> netBalancesPaise) {
        long sum = netBalancesPaise.values().stream().mapToLong(Long::longValue).sum();
        if (sum != 0L) {
            throw new IllegalStateException("Financial invariant violated: net balances sum to " + sum + " paise instead of 0");
        }
    }

    public static double roundToTwoDecimals(double value) {
        double rounded = BigDecimal.valueOf(value)
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
        return rounded == -0.0 ? 0.0 : rounded;
    }
}
