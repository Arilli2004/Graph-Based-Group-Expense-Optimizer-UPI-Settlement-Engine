package com.splitgraph.dsa.strategy;

import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.User;
import com.splitgraph.util.MoneyUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * O(N log N) Greedy Cash-Flow Minimization using Dual Max-Heaps (Creditors & Debtors).
 */
public class GreedySettlementStrategy implements SettlementStrategy {

    private record HeapEntry(User user, long amountPaise) {
    }

    @Override
    public SettlementStrategyType type() {
        return SettlementStrategyType.GREEDY;
    }

    @Override
    public boolean isExactOptimal() {
        return false;
    }

    @Override
    public StrategyExecutionResult settle(Map<User, Long> netBalancesPaise, Comparator<User> userOrder) {
        long startNanos = System.nanoTime();

        Comparator<HeapEntry> maxHeapComparator = (a, b) -> {
            int cmp = Long.compare(b.amountPaise(), a.amountPaise());
            return cmp != 0 ? cmp : userOrder.compare(a.user(), b.user());
        };

        PriorityQueue<HeapEntry> creditorMaxHeap = new PriorityQueue<>(maxHeapComparator);
        PriorityQueue<HeapEntry> debtorMaxHeap = new PriorityQueue<>(maxHeapComparator);

        for (Map.Entry<User, Long> entry : netBalancesPaise.entrySet()) {
            long bal = entry.getValue() != null ? entry.getValue() : 0L;
            if (bal > 0L) {
                creditorMaxHeap.offer(new HeapEntry(entry.getKey(), bal));
            } else if (bal < 0L) {
                debtorMaxHeap.offer(new HeapEntry(entry.getKey(), Math.abs(bal)));
            }
        }

        List<PaiseTransfer> transfers = new ArrayList<>();
        List<AlgorithmStep> steps = new ArrayList<>();
        int stepNum = 1;
        int iterations = 0;

        while (!creditorMaxHeap.isEmpty() && !debtorMaxHeap.isEmpty()) {
            iterations++;
            HeapEntry maxCreditor = creditorMaxHeap.poll();
            HeapEntry maxDebtor = debtorMaxHeap.poll();

            steps.add(new AlgorithmStep(
                    stepNum++,
                    SettlementStepType.CREDITOR_SELECTION,
                    "Select Largest Creditor",
                    maxCreditor.user().getName() + " is owed " + MoneyUtils.formatInr(maxCreditor.amountPaise()),
                    null, null,
                    maxCreditor.user().getId(), maxCreditor.user().getName(),
                    maxCreditor.amountPaise()
            ));

            steps.add(new AlgorithmStep(
                    stepNum++,
                    SettlementStepType.DEBTOR_SELECTION,
                    "Select Largest Debtor",
                    maxDebtor.user().getName() + " owes " + MoneyUtils.formatInr(maxDebtor.amountPaise()),
                    maxDebtor.user().getId(), maxDebtor.user().getName(),
                    null, null,
                    maxDebtor.amountPaise()
            ));

            long settlePaise = Math.min(maxCreditor.amountPaise(), maxDebtor.amountPaise());
            if (settlePaise <= 0L) {
                break;
            }

            transfers.add(new PaiseTransfer(maxDebtor.user(), maxCreditor.user(), settlePaise));

            steps.add(new AlgorithmStep(
                    stepNum++,
                    SettlementStepType.TRANSFER_CALCULATION,
                    "Match & Transfer",
                    maxDebtor.user().getName() + " -> " + maxCreditor.user().getName()
                            + " for " + MoneyUtils.formatInr(settlePaise),
                    maxDebtor.user().getId(), maxDebtor.user().getName(),
                    maxCreditor.user().getId(), maxCreditor.user().getName(),
                    settlePaise
            ));

            long remainingCredit = maxCreditor.amountPaise() - settlePaise;
            long remainingDebt = maxDebtor.amountPaise() - settlePaise;

            if (remainingCredit > 0L) {
                creditorMaxHeap.offer(new HeapEntry(maxCreditor.user(), remainingCredit));
            }
            if (remainingDebt > 0L) {
                debtorMaxHeap.offer(new HeapEntry(maxDebtor.user(), remainingDebt));
            }

            steps.add(new AlgorithmStep(
                    stepNum++,
                    SettlementStepType.BALANCE_UPDATE,
                    "Update Heap Balances",
                    "Remaining credit for " + maxCreditor.user().getName() + ": " + MoneyUtils.formatInr(remainingCredit)
                            + " | Remaining debt for " + maxDebtor.user().getName() + ": " + MoneyUtils.formatInr(remainingDebt),
                    maxDebtor.user().getId(), maxDebtor.user().getName(),
                    maxCreditor.user().getId(), maxCreditor.user().getName(),
                    Math.max(remainingCredit, remainingDebt)
            ));
        }

        steps.add(new AlgorithmStep(
                stepNum,
                SettlementStepType.FINAL_SETTLEMENT,
                "Greedy Optimization Complete",
                "Generated " + transfers.size() + " minimum heap transfers in " + iterations + " iteration(s).",
                null, null, null, null, null
        ));

        long elapsed = System.nanoTime() - startNanos;
        return new StrategyExecutionResult(type(), transfers, iterations, elapsed, false, steps);
    }
}
