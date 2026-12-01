package com.splitgraph.dsa;

import com.splitgraph.dto.DebtCycleDto;
import com.splitgraph.dto.DebtEdgeDto;
import com.splitgraph.dto.MemberBalanceDto;
import com.splitgraph.dto.SimplifyResponse;
import com.splitgraph.dto.TransactionDto;
import com.splitgraph.dto.UserDto;
import com.splitgraph.model.Expense;
import com.splitgraph.model.User;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * Core graph-based debt simplification engine implemented from scratch without external graph libraries.
 *
 * <p>Pipeline:
 * <ol>
 *   <li><b>Net Balance Aggregation (O(E)):</b> Aggregates each member's net balance across all expense splits.</li>
 *   <li><b>Circular Debt Detection (DFS):</b> Traverses the raw pairwise debt graph to identify circular debt chains
 *       (e.g., A -&gt; B -&gt; C -&gt; A) so users can see redundant loops being cancelled.</li>
 *   <li><b>Cash-Flow Minimization (O(N log N)):</b> Uses Dual PriorityQueues (Max-Heaps) for creditors and debtors,
 *       greedily matching the largest creditor with the largest debtor to minimize total transactions.</li>
 * </ol>
 */
@Component
public class DebtSimplifierEngine {

    private static final double EPSILON = 0.01;
    private static final int MAX_REPORTED_CYCLES = 25;

    private enum VisitState {
        UNVISITED,
        VISITING,
        VISITED
    }

    private record UserBalance(User user, double amount) {
    }

    /**
     * Runs the full graph analysis and cash-flow minimization pipeline for a group.
     */
    public SimplifyResponse simplify(Long groupId, String groupName,
                                     Collection<User> members, List<Expense> expenses) {
        Set<User> allParticipants = new LinkedHashSet<>(members);
        double totalSpend = 0.0;

        for (Expense expense : expenses) {
            totalSpend += expense.getAmount() != null ? expense.getAmount() : 0.0;
            allParticipants.add(expense.getPaidBy());
            allParticipants.addAll(expense.getSplits().keySet());
        }

        // Step 1: O(E) Net Balance Aggregation + Raw Adjacency Graph construction
        Map<User, Double> netBalances = computeNetBalances(allParticipants, expenses);
        Map<User, Map<User, Double>> rawAdjacency = buildRawPairwiseAdjacency(allParticipants, expenses);
        List<DebtEdgeDto> rawDebtEdges = extractDebtEdges(rawAdjacency);

        // Step 2: DFS Circular Debt Detection on the raw debt graph
        List<DebtCycleDto> detectedCycles = detectCircularDebts(rawAdjacency);

        // Step 3: O(N log N) Dual Max-Heap Cash-Flow Minimization
        List<TransactionDto> simplifiedTransactions = minimizeCashFlow(netBalances);

        List<MemberBalanceDto> memberBalanceDtos = allParticipants.stream()
                .sorted(userComparator())
                .map(user -> {
                    double balance = roundToTwoDecimals(netBalances.getOrDefault(user, 0.0));
                    String status = balance >= EPSILON ? "CREDITOR"
                            : (balance <= -EPSILON ? "DEBTOR" : "SETTLED");
                    return new MemberBalanceDto(UserDto.from(user), balance, status);
                })
                .toList();

        int rawCount = rawDebtEdges.size();
        int simplifiedCount = simplifiedTransactions.size();
        int saved = Math.max(0, rawCount - simplifiedCount);

        return new SimplifyResponse(
                groupId,
                groupName,
                rawDebtEdges,
                detectedCycles,
                memberBalanceDtos,
                simplifiedTransactions,
                rawCount,
                simplifiedCount,
                saved,
                roundToTwoDecimals(totalSpend)
        );
    }

    /**
     * Step 1: Computes each user's net balance across all expenses in O(E) time,
     * where E is the total number of split entries across all expenses.
     * Positive balance = creditor (is owed money); negative balance = debtor (owes money).
     */
    public Map<User, Double> computeNetBalances(Collection<User> participants, List<Expense> expenses) {
        Map<User, Double> netBalances = new HashMap<>();
        for (User participant : participants) {
            netBalances.put(participant, 0.0);
        }

        for (Expense expense : expenses) {
            User payer = expense.getPaidBy();
            netBalances.putIfAbsent(payer, 0.0);

            for (Map.Entry<User, Double> split : expense.getSplits().entrySet()) {
                User borrower = split.getKey();
                Double owed = split.getValue();
                if (owed == null || owed <= 0.0 || borrower.equals(payer)) {
                    continue;
                }
                netBalances.merge(borrower, -owed, Double::sum);
                netBalances.merge(payer, owed, Double::sum);
            }
        }

        // Round every balance to 2 decimal places to eliminate binary floating-point drift
        for (Map.Entry<User, Double> entry : netBalances.entrySet()) {
            entry.setValue(roundToTwoDecimals(entry.getValue()));
        }
        return netBalances;
    }

    /**
     * Builds the pairwise-netted directed debt adjacency list (u -> v : amount owed by u to v)
     * in O(E) time so direct bilateral debts cancel out while multi-party cycles remain visible.
     */
    public Map<User, Map<User, Double>> buildRawPairwiseAdjacency(Collection<User> participants,
                                                                  List<Expense> expenses) {
        Map<User, Map<User, Double>> grossLedger = new LinkedHashMap<>();
        for (User user : participants) {
            grossLedger.put(user, new LinkedHashMap<>());
        }

        for (Expense expense : expenses) {
            User payer = expense.getPaidBy();
            grossLedger.putIfAbsent(payer, new LinkedHashMap<>());
            for (Map.Entry<User, Double> split : expense.getSplits().entrySet()) {
                User borrower = split.getKey();
                Double owed = split.getValue();
                if (owed == null || owed <= 0.0 || borrower.equals(payer)) {
                    continue;
                }
                grossLedger.computeIfAbsent(borrower, ignored -> new LinkedHashMap<>())
                        .merge(payer, owed, Double::sum);
            }
        }

        Map<User, Map<User, Double>> netPairwiseAdjacency = new LinkedHashMap<>();
        List<User> orderedUsers = grossLedger.keySet().stream().sorted(userComparator()).toList();
        for (User user : orderedUsers) {
            netPairwiseAdjacency.put(user, new LinkedHashMap<>());
        }

        for (int i = 0; i < orderedUsers.size(); i++) {
            User u = orderedUsers.get(i);
            for (int j = i + 1; j < orderedUsers.size(); j++) {
                User v = orderedUsers.get(j);
                double uOwesV = grossLedger.getOrDefault(u, Map.of()).getOrDefault(v, 0.0);
                double vOwesU = grossLedger.getOrDefault(v, Map.of()).getOrDefault(u, 0.0);
                double net = roundToTwoDecimals(uOwesV - vOwesU);

                if (net >= EPSILON) {
                    netPairwiseAdjacency.get(u).put(v, net);
                } else if (net <= -EPSILON) {
                    netPairwiseAdjacency.get(v).put(u, roundToTwoDecimals(-net));
                }
            }
        }
        return netPairwiseAdjacency;
    }

    /**
     * Step 2: Detects circular debt cycles (e.g., A -&gt; B -&gt; C -&gt; A) in the raw debt
     * adjacency list using Depth-First Search (DFS) with recursion-stack tracking.
     */
    public List<DebtCycleDto> detectCircularDebts(Map<User, Map<User, Double>> adjacencyList) {
        List<User> nodes = adjacencyList.keySet().stream().sorted(userComparator()).toList();
        Map<User, VisitState> state = new HashMap<>();
        for (User node : nodes) {
            state.put(node, VisitState.UNVISITED);
        }

        List<DebtCycleDto> cycles = new ArrayList<>();
        Set<String> seenCanonicalCycles = new HashSet<>();
        List<User> recursionStack = new ArrayList<>();
        Map<User, Integer> stackIndexByNode = new HashMap<>();

        for (User startNode : nodes) {
            if (state.get(startNode) == VisitState.UNVISITED && cycles.size() < MAX_REPORTED_CYCLES) {
                dfsFindCycles(startNode, adjacencyList, state, recursionStack,
                        stackIndexByNode, seenCanonicalCycles, cycles);
            }
        }
        return cycles;
    }

    private void dfsFindCycles(User current,
                               Map<User, Map<User, Double>> adjacencyList,
                               Map<User, VisitState> state,
                               List<User> recursionStack,
                               Map<User, Integer> stackIndexByNode,
                               Set<String> seenCanonicalCycles,
                               List<DebtCycleDto> cycles) {
        state.put(current, VisitState.VISITING);
        stackIndexByNode.put(current, recursionStack.size());
        recursionStack.add(current);

        Map<User, Double> neighbors = adjacencyList.getOrDefault(current, Map.of());
        List<User> sortedNeighbors = neighbors.keySet().stream().sorted(userComparator()).toList();

        for (User neighbor : sortedNeighbors) {
            if (cycles.size() >= MAX_REPORTED_CYCLES) {
                break;
            }
            Double edgeWeight = neighbors.get(neighbor);
            if (edgeWeight == null || edgeWeight < EPSILON) {
                continue;
            }

            VisitState neighborState = state.getOrDefault(neighbor, VisitState.UNVISITED);
            if (neighborState == VisitState.VISITING) {
                int cycleStartIdx = stackIndexByNode.get(neighbor);
                List<User> cycleNodes = new ArrayList<>(recursionStack.subList(cycleStartIdx, recursionStack.size()));
                recordCycleIfUnique(cycleNodes, adjacencyList, seenCanonicalCycles, cycles);
            } else if (neighborState == VisitState.UNVISITED) {
                dfsFindCycles(neighbor, adjacencyList, state, recursionStack,
                        stackIndexByNode, seenCanonicalCycles, cycles);
            }
        }

        recursionStack.remove(recursionStack.size() - 1);
        stackIndexByNode.remove(current);
        state.put(current, VisitState.VISITED);
    }

    private void recordCycleIfUnique(List<User> cycleNodes,
                                     Map<User, Map<User, Double>> adjacencyList,
                                     Set<String> seenCanonicalCycles,
                                     List<DebtCycleDto> cycles) {
        if (cycleNodes.size() < 2) {
            return;
        }

        // Rotate cycle to start at the deterministically smallest node to avoid duplicate cycle reporting
        int minIdx = 0;
        for (int i = 1; i < cycleNodes.size(); i++) {
            if (userComparator().compare(cycleNodes.get(i), cycleNodes.get(minIdx)) < 0) {
                minIdx = i;
            }
        }

        List<User> rotated = new ArrayList<>(cycleNodes.size());
        for (int i = 0; i < cycleNodes.size(); i++) {
            rotated.add(cycleNodes.get((minIdx + i) % cycleNodes.size()));
        }

        String canonicalKey = rotated.stream()
                .map(this::stableUserKey)
                .reduce((a, b) -> a + "->" + b)
                .orElse("");

        if (!seenCanonicalCycles.add(canonicalKey)) {
            return;
        }

        double bottleneck = Double.MAX_VALUE;
        for (int i = 0; i < rotated.size(); i++) {
            User from = rotated.get(i);
            User to = rotated.get((i + 1) % rotated.size());
            double weight = adjacencyList.getOrDefault(from, Map.of()).getOrDefault(to, 0.0);
            bottleneck = Math.min(bottleneck, weight);
        }

        List<Long> nodeIds = new ArrayList<>(rotated.size() + 1);
        List<String> nodeNames = new ArrayList<>(rotated.size() + 1);
        for (User node : rotated) {
            nodeIds.add(node.getId());
            nodeNames.add(node.getName());
        }
        // Close the loop explicitly for UI display (e.g., Rahul -> Karthik -> Ananya -> Rahul)
        nodeIds.add(rotated.get(0).getId());
        nodeNames.add(rotated.get(0).getName());

        String cyclePath = String.join(" -> ", nodeNames);
        cycles.add(new DebtCycleDto(nodeIds, nodeNames, cyclePath, roundToTwoDecimals(bottleneck)));
    }

    /**
     * Step 3: Minimizes cash flow using Dual Max-Heaps (PriorityQueues) in O(N log N) time.
     * Always matches the largest remaining creditor with the largest remaining debtor.
     */
    public List<TransactionDto> minimizeCashFlow(Map<User, Double> netBalances) {
        Comparator<UserBalance> maxHeapComparator = (a, b) -> {
            int cmp = Double.compare(b.amount(), a.amount());
            return cmp != 0 ? cmp : userComparator().compare(a.user(), b.user());
        };

        PriorityQueue<UserBalance> creditorMaxHeap = new PriorityQueue<>(maxHeapComparator);
        PriorityQueue<UserBalance> debtorMaxHeap = new PriorityQueue<>(maxHeapComparator);

        for (Map.Entry<User, Double> entry : netBalances.entrySet()) {
            double balance = roundToTwoDecimals(entry.getValue());
            if (balance >= EPSILON) {
                creditorMaxHeap.offer(new UserBalance(entry.getKey(), balance));
            } else if (balance <= -EPSILON) {
                debtorMaxHeap.offer(new UserBalance(entry.getKey(), roundToTwoDecimals(-balance)));
            }
        }

        List<TransactionDto> transactions = new ArrayList<>();
        while (!creditorMaxHeap.isEmpty() && !debtorMaxHeap.isEmpty()) {
            UserBalance maxCreditor = creditorMaxHeap.poll();
            UserBalance maxDebtor = debtorMaxHeap.poll();

            double settleAmount = roundToTwoDecimals(Math.min(maxCreditor.amount(), maxDebtor.amount()));
            if (settleAmount < EPSILON) {
                break;
            }

            String upiLink = generateUpiDeepLink(maxCreditor.user(), settleAmount);
            transactions.add(new TransactionDto(
                    UserDto.from(maxDebtor.user()),
                    UserDto.from(maxCreditor.user()),
                    settleAmount,
                    upiLink
            ));

            double remainingCredit = roundToTwoDecimals(maxCreditor.amount() - settleAmount);
            double remainingDebt = roundToTwoDecimals(maxDebtor.amount() - settleAmount);

            if (remainingCredit >= EPSILON) {
                creditorMaxHeap.offer(new UserBalance(maxCreditor.user(), remainingCredit));
            }
            if (remainingDebt >= EPSILON) {
                debtorMaxHeap.offer(new UserBalance(maxDebtor.user(), remainingDebt));
            }
        }

        return transactions;
    }

    /**
     * Generates a standards-compliant UPI deep link for instant settlement via any Indian UPI app.
     */
    public String generateUpiDeepLink(User receiver, double amount) {
        String encodedName = URLEncoder.encode(receiver.getName(), StandardCharsets.UTF_8)
                .replace("+", "%20");
        String formattedAmount = String.format(Locale.US, "%.2f", roundToTwoDecimals(amount));
        return "upi://pay?pa=" + receiver.getUpiId().trim()
                + "&pn=" + encodedName
                + "&am=" + formattedAmount
                + "&cu=INR";
    }

    private List<DebtEdgeDto> extractDebtEdges(Map<User, Map<User, Double>> adjacencyList) {
        List<DebtEdgeDto> edges = new ArrayList<>();
        for (Map.Entry<User, Map<User, Double>> fromEntry : adjacencyList.entrySet()) {
            User from = fromEntry.getKey();
            for (Map.Entry<User, Double> toEntry : fromEntry.getValue().entrySet()) {
                double amount = roundToTwoDecimals(toEntry.getValue());
                if (amount >= EPSILON) {
                    edges.add(new DebtEdgeDto(UserDto.from(from), UserDto.from(toEntry.getKey()), amount));
                }
            }
        }
        return edges;
    }

    public static double roundToTwoDecimals(double value) {
        double rounded = BigDecimal.valueOf(value)
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
        return rounded == -0.0 ? 0.0 : rounded;
    }

    private Comparator<User> userComparator() {
        return Comparator
                .comparing((User u) -> u.getId() != null ? u.getId() : Long.MAX_VALUE)
                .thenComparing(User::getName, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(User::getUpiId, String.CASE_INSENSITIVE_ORDER);
    }

    private String stableUserKey(User user) {
        return user.getId() != null
                ? "id:" + user.getId()
                : "upi:" + user.getUpiId() + ":" + user.getName();
    }
}
