package com.splitgraph.dsa.strategy;

import com.splitgraph.exception.BadRequestException;
import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.User;
import com.splitgraph.util.MoneyUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Exact Bitmask Dynamic Programming Settlement Optimizer.
 *
 * <p>Partitions the set of M non-zero balances into the maximum number K of disjoint zero-sum subsets,
 * guaranteeing the exact minimum number of transactions (M - K).
 *
 * <p>Complexity: O(2^M * M + 3^M) time and O(2^M) space, bounded to {@value #MAX_NON_ZERO_USERS}
 * non-zero participants.
 */
public class BitmaskSettlementStrategy implements SettlementStrategy {

    public static final int MAX_NON_ZERO_USERS = 16;

    @Override
    public SettlementStrategyType type() {
        return SettlementStrategyType.BITMASK;
    }

    @Override
    public boolean isExactOptimal() {
        return true;
    }

    @Override
    public StrategyExecutionResult settle(Map<User, Long> netBalancesPaise, Comparator<User> userOrder) {
        long startNanos = System.nanoTime();

        List<User> users = netBalancesPaise.keySet().stream()
                .filter(u -> netBalancesPaise.getOrDefault(u, 0L) != 0L)
                .sorted(userOrder)
                .toList();

        int m = users.size();
        if (m == 0) {
            return new StrategyExecutionResult(type(), List.of(), 0, System.nanoTime() - startNanos, true, List.of());
        }
        if (m > MAX_NON_ZERO_USERS) {
            throw new BadRequestException(
                    "Bitmask DP strategy supports at most " + MAX_NON_ZERO_USERS
                            + " non-zero members (received " + m + "). Use GREEDY instead.");
        }

        long[] balances = new long[m];
        long totalSum = 0L;
        for (int i = 0; i < m; i++) {
            balances[i] = netBalancesPaise.getOrDefault(users.get(i), 0L);
            totalSum += balances[i];
        }
        if (totalSum != 0L) {
            throw new BadRequestException("Cannot run bitmask DP when net balances do not sum to zero (delta=" + totalSum + " paise)");
        }

        int fullMask = (1 << m) - 1;
        long[] subsetSum = new long[1 << m];
        int[] dp = new int[1 << m];
        int[] chosenSubmask = new int[1 << m];
        Arrays.fill(dp, -1);
        dp[0] = 0;

        int iterations = 0;
        for (int mask = 1; mask <= fullMask; mask++) {
            int lsb = mask & -mask;
            int bitIdx = Integer.numberOfTrailingZeros(lsb);
            subsetSum[mask] = subsetSum[mask ^ lsb] + balances[bitIdx];
        }

        for (int mask = 1; mask <= fullMask; mask++) {
            if (subsetSum[mask] != 0L) {
                continue;
            }
            for (int sub = mask; sub > 0; sub = (sub - 1) & mask) {
                iterations++;
                if (subsetSum[sub] != 0L) {
                    continue;
                }
                int rest = mask ^ sub;
                if (dp[rest] != -1 && dp[rest] + 1 > dp[mask]) {
                    dp[mask] = dp[rest] + 1;
                    chosenSubmask[mask] = sub;
                }
            }
        }

        List<PaiseTransfer> transfers = new ArrayList<>();
        List<AlgorithmStep> steps = new ArrayList<>();
        int stepNum = 1;

        int cursor = fullMask;
        while (cursor > 0) {
            int componentMask = chosenSubmask[cursor] != 0 ? chosenSubmask[cursor] : cursor;
            cursor ^= componentMask;

            List<PaiseTransfer> componentTransfers = settleZeroSumComponent(componentMask, users, balances);
            for (PaiseTransfer tx : componentTransfers) {
                transfers.add(tx);
                steps.add(new AlgorithmStep(
                        stepNum++,
                        SettlementStepType.TRANSFER_CALCULATION,
                        "Bitmask Zero-Sum Component",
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
                "Bitmask DP Complete",
                "Partitioned into " + dp[fullMask] + " zero-sum subset(s); optimal transfers: " + transfers.size(),
                null, null, null, null, null
        ));

        long elapsed = System.nanoTime() - startNanos;
        return new StrategyExecutionResult(type(), transfers, iterations, elapsed, true, steps);
    }

    private List<PaiseTransfer> settleZeroSumComponent(int mask, List<User> users, long[] balances) {
        List<Integer> debtors = new ArrayList<>();
        List<Integer> creditors = new ArrayList<>();
        long[] local = new long[users.size()];

        for (int i = 0; i < users.size(); i++) {
            if ((mask & (1 << i)) != 0) {
                local[i] = balances[i];
                if (local[i] < 0) {
                    debtors.add(i);
                } else if (local[i] > 0) {
                    creditors.add(i);
                }
            }
        }

        List<PaiseTransfer> result = new ArrayList<>();
        int dIdx = 0;
        int cIdx = 0;
        while (dIdx < debtors.size() && cIdx < creditors.size()) {
            int d = debtors.get(dIdx);
            int c = creditors.get(cIdx);
            long transfer = Math.min(-local[d], local[c]);
            if (transfer > 0L) {
                result.add(new PaiseTransfer(users.get(d), users.get(c), transfer));
                local[d] += transfer;
                local[c] -= transfer;
            }
            if (local[d] == 0L) {
                dIdx++;
            }
            if (local[c] == 0L) {
                cIdx++;
            }
        }
        return result;
    }
}
