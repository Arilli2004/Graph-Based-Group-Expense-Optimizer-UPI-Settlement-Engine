package com.splitgraph.dsa.simulator;

import com.splitgraph.dsa.DebtSimplifierEngine;
import com.splitgraph.dsa.engine.OptimizationResultV2;
import com.splitgraph.dto.UserDto;
import com.splitgraph.dto.v2.SimulationRequest;
import com.splitgraph.dto.v2.SimulationResponse;
import com.splitgraph.exception.BadRequestException;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseCategory;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.ExpenseStatus;
import com.splitgraph.model.PaymentStatus;
import com.splitgraph.model.Settlement;
import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.SplitType;
import com.splitgraph.model.User;
import com.splitgraph.util.MoneyUtils;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Pure snapshot-based What-If Settlement Simulator.
 * Operates exclusively on in-memory copies and never persists or mutates database records.
 */
@Service
public class WhatIfSimulatorService {

    private final DebtSimplifierEngine engine;

    public WhatIfSimulatorService(DebtSimplifierEngine engine) {
        this.engine = engine;
    }

    public SimulationResponse simulate(ExpenseGroup group,
                                       List<Expense> persistedExpenses,
                                       SimulationRequest request) {
        return simulate(group, persistedExpenses, List.of(), request);
    }

    public SimulationResponse simulate(ExpenseGroup group,
                                       List<Expense> persistedExpenses,
                                       List<Settlement> confirmedSettlements,
                                       SimulationRequest request) {
        SettlementStrategyType strategy = request.strategy() != null
                ? request.strategy()
                : SettlementStrategyType.GREEDY;

        // Baseline snapshot
        Set<User> baselineMembers = new LinkedHashSet<>(group.getMembers());
        List<Expense> baselineExpenses = persistedExpenses.stream()
                .filter(e -> e.getStatus() == ExpenseStatus.ACTIVE)
                .toList();

        OptimizationResultV2 baseline = engine.optimizeV2(
                baselineMembers, baselineExpenses, confirmedSettlements, strategy, true);

        // Build mutable in-memory simulation copy
        Map<Long, User> simUsersById = baselineMembers.stream()
                .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));

        long nextTempUserId = -1L;
        if (request.addedMembers() != null) {
            for (SimulationRequest.TempMember temp : request.addedMembers()) {
                User virtualUser = new User(nextTempUserId--, temp.name().trim(), null, temp.upiId().trim().toLowerCase());
                simUsersById.put(virtualUser.getId(), virtualUser);
            }
        }

        if (request.removedMemberIds() != null && !request.removedMemberIds().isEmpty()) {
            for (Long removeId : request.removedMemberIds()) {
                simUsersById.remove(removeId);
            }
        }

        Set<Long> removedExpenseIds = request.removedExpenseIds() != null
                ? Set.copyOf(request.removedExpenseIds())
                : Set.of();

        Map<Long, Long> modifiedExpenseAmounts = new LinkedHashMap<>();
        if (request.modifiedExpenses() != null) {
            for (SimulationRequest.ModifiedExpense mod : request.modifiedExpenses()) {
                if (mod.newAmountPaise() <= 0L) {
                    throw new BadRequestException("Simulated modified expense amount must be positive");
                }
                modifiedExpenseAmounts.put(mod.expenseId(), mod.newAmountPaise());
            }
        }

        List<Expense> simulatedExpenses = new ArrayList<>();
        for (Expense orig : baselineExpenses) {
            if (removedExpenseIds.contains(orig.getId())) {
                continue;
            }
            if (!simUsersById.containsKey(orig.getPaidBy().getId())) {
                continue;
            }

            long targetAmountPaise = modifiedExpenseAmounts.getOrDefault(orig.getId(), orig.getAmountPaise());
            Map<User, Long> origSplits = orig.getPaiseSplits();
            Map<User, Long> adjustedSplits = new LinkedHashMap<>();

            List<User> eligibleSplitUsers = origSplits.keySet().stream()
                    .filter(u -> simUsersById.containsKey(u.getId()))
                    .toList();
            if (eligibleSplitUsers.isEmpty()) {
                continue;
            }

            if (targetAmountPaise == orig.getAmountPaise() && eligibleSplitUsers.size() == origSplits.size()) {
                adjustedSplits.putAll(origSplits);
            } else if (orig.getSplitType() == SplitType.EQUAL || eligibleSplitUsers.size() != origSplits.size()) {
                adjustedSplits.putAll(splitEquallyPaise(targetAmountPaise, eligibleSplitUsers));
            } else {
                // Scale exact splits proportionally while preserving exact paise sum
                long origSum = origSplits.values().stream().mapToLong(Long::longValue).sum();
                long allocated = 0L;
                for (int i = 0; i < eligibleSplitUsers.size(); i++) {
                    User u = eligibleSplitUsers.get(i);
                    long share = (i == eligibleSplitUsers.size() - 1)
                            ? (targetAmountPaise - allocated)
                            : Math.round((double) origSplits.get(u) / origSum * targetAmountPaise);
                    adjustedSplits.put(u, share);
                    allocated += share;
                }
            }

            simulatedExpenses.add(new Expense(
                    orig.getDescription(),
                    targetAmountPaise,
                    orig.getPaidBy(),
                    group,
                    orig.getSplitType(),
                    orig.getCategory(),
                    orig.getNotes(),
                    orig.getCreatedById(),
                    adjustedSplits
            ));
        }

        // Apply temporary added expenses
        if (request.addedExpenses() != null) {
            for (SimulationRequest.TempExpense tempExp : request.addedExpenses()) {
                User payer = simUsersById.get(tempExp.paidByUserId());
                if (payer == null) {
                    throw new BadRequestException("Simulated payer user ID " + tempExp.paidByUserId() + " not found in simulation members");
                }
                if (tempExp.amountPaise() <= 0L) {
                    throw new BadRequestException("Simulated expense amount must be greater than zero");
                }

                Map<User, Long> splits;
                if (tempExp.splitType() == SplitType.EXACT && tempExp.exactSplitsPaise() != null && !tempExp.exactSplitsPaise().isEmpty()) {
                    splits = new LinkedHashMap<>();
                    long sum = 0L;
                    for (Map.Entry<Long, Long> entry : tempExp.exactSplitsPaise().entrySet()) {
                        User participant = simUsersById.get(entry.getKey());
                        if (participant == null) {
                            throw new BadRequestException("Simulated participant " + entry.getKey() + " not in group");
                        }
                        splits.put(participant, entry.getValue());
                        sum += entry.getValue();
                    }
                    if (sum != tempExp.amountPaise()) {
                        throw new BadRequestException("Simulated exact splits sum (" + sum + ") must match amount (" + tempExp.amountPaise() + ")");
                    }
                } else {
                    List<User> participants = (tempExp.participantUserIds() == null || tempExp.participantUserIds().isEmpty())
                            ? new ArrayList<>(simUsersById.values())
                            : tempExp.participantUserIds().stream()
                                    .map(id -> {
                                        User u = simUsersById.get(id);
                                        if (u == null) {
                                            throw new BadRequestException("Simulated participant " + id + " not in group");
                                        }
                                        return u;
                                    }).toList();
                    splits = splitEquallyPaise(tempExp.amountPaise(), participants);
                }

                simulatedExpenses.add(new Expense(
                        tempExp.description().trim(),
                        tempExp.amountPaise(),
                        payer,
                        group,
                        tempExp.splitType() != null ? tempExp.splitType() : SplitType.EQUAL,
                        ExpenseCategory.GENERAL,
                        "Simulated expense",
                        null,
                        splits
                ));
            }
        }

        // Apply simulated payments as offsetting settlements (payer pays receiver -> payer credited, receiver debited)
        if (request.simulatedPayments() != null) {
            for (SimulationRequest.SimulatedPayment simPay : request.simulatedPayments()) {
                User payer = simUsersById.get(simPay.fromUserId());
                User receiver = simUsersById.get(simPay.toUserId());
                if (payer == null || receiver == null || payer.equals(receiver)) {
                    throw new BadRequestException("Invalid simulated payment participants");
                }
                if (simPay.amountPaise() <= 0L) {
                    throw new BadRequestException("Simulated payment amount must be positive");
                }
                simulatedExpenses.add(new Expense(
                        "Simulated Settlement Payment",
                        simPay.amountPaise(),
                        payer,
                        group,
                        SplitType.EXACT,
                        ExpenseCategory.GENERAL,
                        "Simulation",
                        null,
                        Map.of(receiver, simPay.amountPaise())
                ));
            }
        }

        OptimizationResultV2 simulated = engine.optimizeV2(
                simUsersById.values(), simulatedExpenses, confirmedSettlements, strategy, true);

        return new SimulationResponse(
                group.getId(),
                strategy,
                toSnapshot(baseline),
                toSnapshot(simulated),
                simulated.transfers().size() - baseline.transfers().size(),
                simulated.totalVolumePaise() - baseline.totalVolumePaise()
        );
    }

    private SimulationResponse.SnapshotSummary toSnapshot(OptimizationResultV2 res) {
        List<SimulationResponse.SimulatedBalance> balances = res.netBalancesPaise().entrySet().stream()
                .map(e -> new SimulationResponse.SimulatedBalance(
                        UserDto.from(e.getKey()),
                        e.getValue(),
                        MoneyUtils.paiseToRupees(e.getValue())))
                .toList();

        List<SimulationResponse.SimulatedTransfer> transfers = res.transfers().stream()
                .map(t -> new SimulationResponse.SimulatedTransfer(
                        UserDto.from(t.from()),
                        UserDto.from(t.to()),
                        t.amountPaise(),
                        MoneyUtils.paiseToRupees(t.amountPaise()),
                        engine.generateUpiDeepLink(t.to(), t.amountPaise(), null)))
                .toList();

        return new SimulationResponse.SnapshotSummary(
                res.rawDebtEdges().size(),
                res.transfers().size(),
                res.detectedCycles().size(),
                res.totalVolumePaise(),
                balances,
                transfers,
                res.benchmarks()
        );
    }

    private Map<User, Long> splitEquallyPaise(long totalPaise, List<User> participants) {
        int count = participants.size();
        long base = totalPaise / count;
        long rem = totalPaise % count;
        Map<User, Long> map = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            map.put(participants.get(i), base + (i < rem ? 1L : 0L));
        }
        return map;
    }
}
