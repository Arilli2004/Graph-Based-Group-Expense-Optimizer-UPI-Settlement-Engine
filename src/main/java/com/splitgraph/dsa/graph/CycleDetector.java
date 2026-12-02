package com.splitgraph.dsa.graph;

import com.splitgraph.dto.DebtCycleDto;
import com.splitgraph.model.User;
import com.splitgraph.util.MoneyUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Directed graph circular debt detector implemented via three-color Depth-First Search (DFS).
 * Tracks UNVISITED / VISITING / VISITED node states, active recursion stack, edge weights in paise,
 * and computes each cycle's bottleneck amount without mutating settlement balances.
 */
public class CycleDetector {

    private static final int MAX_REPORTED_CYCLES = 25;

    private enum VisitState {
        UNVISITED,
        VISITING,
        VISITED
    }

    public List<DebtCycleDto> detectCycles(Map<User, Map<User, Long>> adjacencyList,
                                           Comparator<User> userOrder) {
        List<User> nodes = adjacencyList.keySet().stream().sorted(userOrder).toList();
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
                dfs(startNode, adjacencyList, userOrder, state, recursionStack,
                        stackIndexByNode, seenCanonicalCycles, cycles);
            }
        }
        return cycles;
    }

    private void dfs(User current,
                     Map<User, Map<User, Long>> adjacencyList,
                     Comparator<User> userOrder,
                     Map<User, VisitState> state,
                     List<User> recursionStack,
                     Map<User, Integer> stackIndexByNode,
                     Set<String> seenCanonicalCycles,
                     List<DebtCycleDto> cycles) {
        state.put(current, VisitState.VISITING);
        stackIndexByNode.put(current, recursionStack.size());
        recursionStack.add(current);

        Map<User, Long> neighbors = adjacencyList.getOrDefault(current, Map.of());
        List<User> sortedNeighbors = neighbors.keySet().stream().sorted(userOrder).toList();

        for (User neighbor : sortedNeighbors) {
            if (cycles.size() >= MAX_REPORTED_CYCLES) {
                break;
            }
            Long weightPaise = neighbors.get(neighbor);
            if (weightPaise == null || weightPaise <= 0L) {
                continue;
            }

            VisitState neighborState = state.getOrDefault(neighbor, VisitState.UNVISITED);
            if (neighborState == VisitState.VISITING) {
                int cycleStartIdx = stackIndexByNode.get(neighbor);
                List<User> cycleNodes = new ArrayList<>(recursionStack.subList(cycleStartIdx, recursionStack.size()));
                recordCycleIfUnique(cycleNodes, adjacencyList, userOrder, seenCanonicalCycles, cycles);
            } else if (neighborState == VisitState.UNVISITED) {
                dfs(neighbor, adjacencyList, userOrder, state, recursionStack,
                        stackIndexByNode, seenCanonicalCycles, cycles);
            }
        }

        recursionStack.remove(recursionStack.size() - 1);
        stackIndexByNode.remove(current);
        state.put(current, VisitState.VISITED);
    }

    private void recordCycleIfUnique(List<User> cycleNodes,
                                     Map<User, Map<User, Long>> adjacencyList,
                                     Comparator<User> userOrder,
                                     Set<String> seenCanonicalCycles,
                                     List<DebtCycleDto> cycles) {
        if (cycleNodes.size() < 2) {
            return;
        }

        int minIdx = 0;
        for (int i = 1; i < cycleNodes.size(); i++) {
            if (userOrder.compare(cycleNodes.get(i), cycleNodes.get(minIdx)) < 0) {
                minIdx = i;
            }
        }

        List<User> rotated = new ArrayList<>(cycleNodes.size());
        for (int i = 0; i < cycleNodes.size(); i++) {
            rotated.add(cycleNodes.get((minIdx + i) % cycleNodes.size()));
        }

        String canonicalKey = rotated.stream()
                .map(u -> u.getId() != null ? "id:" + u.getId() : "upi:" + u.getUpiId() + ":" + u.getName())
                .reduce((a, b) -> a + "->" + b)
                .orElse("");

        if (!seenCanonicalCycles.add(canonicalKey)) {
            return;
        }

        long bottleneckPaise = Long.MAX_VALUE;
        for (int i = 0; i < rotated.size(); i++) {
            User from = rotated.get(i);
            User to = rotated.get((i + 1) % rotated.size());
            long weight = adjacencyList.getOrDefault(from, Map.of()).getOrDefault(to, 0L);
            bottleneckPaise = Math.min(bottleneckPaise, weight);
        }
        if (bottleneckPaise == Long.MAX_VALUE) {
            bottleneckPaise = 0L;
        }

        List<Long> nodeIds = new ArrayList<>(rotated.size() + 1);
        List<String> nodeNames = new ArrayList<>(rotated.size() + 1);
        for (User node : rotated) {
            nodeIds.add(node.getId());
            nodeNames.add(node.getName());
        }
        nodeIds.add(rotated.get(0).getId());
        nodeNames.add(rotated.get(0).getName());

        String cyclePath = String.join(" -> ", nodeNames);
        cycles.add(new DebtCycleDto(nodeIds, nodeNames, cyclePath, MoneyUtils.paiseToRupees(bottleneckPaise)));
    }
}
