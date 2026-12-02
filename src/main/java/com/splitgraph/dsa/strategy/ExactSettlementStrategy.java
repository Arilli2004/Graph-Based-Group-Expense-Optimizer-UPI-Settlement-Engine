package com.splitgraph.dsa.strategy;

import com.splitgraph.exception.BadRequestException;
import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.User;
import com.splitgraph.util.MoneyUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Exact Minimum-Transaction Optimizer using Backtracking with Zero-Sum Pair Elimination
 * and Branch-and-Bound Pruning.
 *
 * <p>Complexity: Worst-case exponential in the number of remaining non-zero balances after exact-pair
 * cancellation; bounded to {@value #MAX_NON_ZERO_USERS} non-zero members to protect request latency.
 */
public class ExactSettlementStrategy implements SettlementStrategy {

    public static final int MAX_NON_ZERO_USERS = 18;
    public static final int MAX_SEARCH_STATES = 500_000;

    @Override
    public SettlementStrategyType type() {
        return SettlementStrategyType.EXACT;
    }

    @Override
    public boolean isExactOptimal() {
        return true;
    }

    @Override
    public StrategyExecutionResult settle(Map<User, Long> netBalancesPaise, Comparator<User> userOrder) {
        long startNanos = System.nanoTime();

        List<User> orderedUsers = netBalancesPaise.keySet().stream()
                .filter(u -> netBalancesPaise.getOrDefault(u, 0L) != 0L)
                .sorted(userOrder)
                .toList();

        if (orderedUsers.size() > MAX_NON_ZERO_USERS) {
            throw new BadRequestException(
                    "Exact backtracking strategy supports at most " + MAX_NON_ZERO_USERS
                            + " non-zero members (received " + orderedUsers.size() + "). Use GREEDY instead.");
        }

        List<PaiseTransfer> transfers = new ArrayList<>();
        List<AlgorithmStep> steps = new ArrayList<>();
        int stepNum = 1;
        AtomicInteger iterations = new AtomicInteger(0);

        // Pre-pass: greedily match exact opposite pairs (guaranteed optimal)
        List<User> remainingUsers = new ArrayList<>();
        List<Long> remainingBalances = new ArrayList<>();
        Map<Long, List<Integer>> byBalance = new HashMap<>();
        boolean[] matched = new boolean[orderedUsers.size()];
        long[] initialBalances = orderedUsers.stream().mapToLong(u -> netBalancesPaise.getOrDefault(u, 0L)).toArray();

        for (int i = 0; i < orderedUsers.size(); i++) {
            byBalance.computeIfAbsent(initialBalances[i], ignored -> new ArrayList<>()).add(i);
        }

        for (int i = 0; i < orderedUsers.size(); i++) {
            if (matched[i]) {
                continue;
            }
            long bal = initialBalances[i];
            List<Integer> opposites = byBalance.get(-bal);
            Integer partnerIdx = null;
            if (opposites != null) {
                for (int cand : opposites) {
                    if (!matched[cand] && cand > i) {
                        partnerIdx = cand;
                        break;
                    }
                }
            }
            if (partnerIdx != null) {
                matched[i] = true;
                matched[partnerIdx] = true;
                User u1 = orderedUsers.get(i);
                User u2 = orderedUsers.get(partnerIdx);
                User debtor = bal < 0 ? u1 : u2;
                User creditor = bal < 0 ? u2 : u1;
                long amt = Math.abs(bal);
                transfers.add(new PaiseTransfer(debtor, creditor, amt));
                iterations.incrementAndGet();
                steps.add(new AlgorithmStep(
                        stepNum++,
                        SettlementStepType.TRANSFER_CALCULATION,
                        "Exact Zero-Sum Pair",
                        debtor.getName() + " <-> " + creditor.getName() + " cancel out via " + MoneyUtils.formatInr(amt),
                        debtor.getId(), debtor.getName(),
                        creditor.getId(), creditor.getName(),
                        amt
                ));
            }
        }

        for (int i = 0; i < orderedUsers.size(); i++) {
            if (!matched[i]) {
                remainingUsers.add(orderedUsers.get(i));
                remainingBalances.add(initialBalances[i]);
            }
        }

        if (!remainingUsers.isEmpty()) {
            long[] balArr = remainingBalances.stream().mapToLong(Long::longValue).toArray();
            List<PaiseTransfer> bestSearchTransfers = new ArrayList<>();
            int[] bestCount = {Integer.MAX_VALUE};
            backtrack(0, balArr, remainingUsers, new ArrayList<>(), bestSearchTransfers, bestCount, iterations);
            for (PaiseTransfer tx : bestSearchTransfers) {
                transfers.add(tx);
                steps.add(new AlgorithmStep(
                        stepNum++,
                        SettlementStepType.TRANSFER_CALCULATION,
                        "Exact Backtracking Transfer",
                        tx.from().getName() + " -> " + tx.to().getName() + " for " + MoneyUtils.formatInr(tx.amountPaise()),
                        tx.from().getId(), tx.from().getName(),
                        tx.to().getId(), tx.to().getName(),
                        tx.amountPaise()
                ));
            }
        }

        steps.add(new AlgorithmStep(
                stepNum,
                SettlementStepType.FINAL_SETTLEMENT,
                "Exact Optimization Complete",
                "Proven global minimum: " + transfers.size() + " transfer(s) in " + iterations.get() + " search states.",
                null, null, null, null, null
        ));

        long elapsed = System.nanoTime() - startNanos;
        return new StrategyExecutionResult(type(), transfers, iterations.get(), elapsed, true, steps);
    }

    private void backtrack(int idx,
                           long[] balances,
                           List<User> users,
                           List<PaiseTransfer> currentTransfers,
                           List<PaiseTransfer> bestTransfers,
                           int[] bestCount,
                           AtomicInteger iterations) {
        while (idx < balances.length && balances[idx] == 0L) {
            idx++;
        }
        if (idx == balances.length) {
            if (currentTransfers.size() < bestCount[0]) {
                bestCount[0] = currentTransfers.size();
                bestTransfers.clear();
                bestTransfers.addAll(currentTransfers);
            }
            return;
        }
        if (currentTransfers.size() + 1 >= bestCount[0]) {
            return;
        }

        if (iterations.incrementAndGet() > MAX_SEARCH_STATES) {
            throw new BadRequestException(
                    "Exact backtracking exceeded state budget (" + MAX_SEARCH_STATES
                            + " states). Use GREEDY fallback for dense large graphs.");
        }
        long currentBal = balances[idx];
        Set<Long> triedValues = new HashSet<>();

        for (int j = idx + 1; j < balances.length; j++) {
            long targetBal = balances[j];
            if (targetBal == 0L || (currentBal > 0) == (targetBal > 0)) {
                continue;
            }
            if (!triedValues.add(targetBal)) {
                continue;
            }

            long settlePaise = Math.min(Math.abs(currentBal), Math.abs(targetBal));
            User from = currentBal < 0 ? users.get(idx) : users.get(j);
            User to = currentBal < 0 ? users.get(j) : users.get(idx);

            long nextCurrent = currentBal < 0 ? currentBal + settlePaise : currentBal - settlePaise;
            long nextTarget = targetBal < 0 ? targetBal + settlePaise : targetBal - settlePaise;

            balances[idx] = nextCurrent;
            balances[j] = nextTarget;
            currentTransfers.add(new PaiseTransfer(from, to, settlePaise));

            int nextIdx = nextCurrent == 0L ? idx + 1 : idx;
            backtrack(nextIdx, balances, users, currentTransfers, bestTransfers, bestCount, iterations);

            currentTransfers.remove(currentTransfers.size() - 1);
            balances[idx] = currentBal;
            balances[j] = targetBal;

            // Exact cancellation at this branch is always optimal for idx
            if (targetBal + currentBal == 0L) {
                break;
            }
        }
    }
}
