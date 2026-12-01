package com.splitgraph.service;

import com.splitgraph.dsa.DebtSimplifierEngine;
import com.splitgraph.dto.CreateExpenseRequest;
import com.splitgraph.dto.ExpenseResponse;
import com.splitgraph.dto.SimplifyResponse;
import com.splitgraph.exception.BadRequestException;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.SplitType;
import com.splitgraph.model.User;
import com.splitgraph.repository.ExpenseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Handles recording group expenses, validating equal/exact split invariants,
 * and delegating debt graph optimization to {@link DebtSimplifierEngine}.
 */
@Service
public class ExpenseService {

    private static final double SPLIT_SUM_TOLERANCE = 0.02;

    private final GroupService groupService;
    private final ExpenseRepository expenseRepository;
    private final DebtSimplifierEngine debtSimplifierEngine;

    public ExpenseService(GroupService groupService,
                          ExpenseRepository expenseRepository,
                          DebtSimplifierEngine debtSimplifierEngine) {
        this.groupService = groupService;
        this.expenseRepository = expenseRepository;
        this.debtSimplifierEngine = debtSimplifierEngine;
    }

    @Transactional
    public ExpenseResponse addExpense(Long groupId, CreateExpenseRequest request) {
        ExpenseGroup group = groupService.findGroupWithMembersOrThrow(groupId);
        if (group.getMembers().isEmpty()) {
            throw new BadRequestException("Cannot add an expense to a group with no members");
        }

        Map<Long, User> membersById = group.getMembers().stream()
                .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));

        User payer = membersById.get(request.paidByUserId());
        if (payer == null) {
            throw new BadRequestException("Payer user ID " + request.paidByUserId() + " is not a member of this group");
        }

        double totalAmount = DebtSimplifierEngine.roundToTwoDecimals(request.amount());
        if (totalAmount < 0.01) {
            throw new BadRequestException("Expense amount must be at least ₹0.01");
        }

        Map<User, Double> computedSplits = request.splitType() == SplitType.EQUAL
                ? buildEqualSplits(totalAmount, request.participantUserIds(), group, membersById)
                : buildExactSplits(totalAmount, request.exactSplits(), membersById);

        Expense expense = new Expense(
                request.description().trim(),
                totalAmount,
                payer,
                group,
                request.splitType(),
                computedSplits
        );
        Expense saved = expenseRepository.save(expense);
        return ExpenseResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public List<ExpenseResponse> getGroupExpenses(Long groupId) {
        groupService.findGroupWithMembersOrThrow(groupId);
        return expenseRepository.findByGroupIdWithDetails(groupId).stream()
                .map(ExpenseResponse::from)
                .toList();
    }

    @Transactional
    public void deleteExpense(Long groupId, Long expenseId) {
        Expense expense = expenseRepository.findByIdAndGroupId(expenseId, groupId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Expense " + expenseId + " not found in group " + groupId));
        expenseRepository.delete(expense);
    }

    @Transactional(readOnly = true)
    public SimplifyResponse simplifyGroupDebts(Long groupId) {
        ExpenseGroup group = groupService.findGroupWithMembersOrThrow(groupId);
        List<Expense> expenses = expenseRepository.findByGroupIdWithDetails(groupId);
        return debtSimplifierEngine.simplify(group.getId(), group.getGroupName(), group.getMembers(), expenses);
    }

    /**
     * Splits {@code totalAmount} equally in exact integer paise so the sum of shares always matches
     * the total expense amount without losing or inventing pennies.
     */
    private Map<User, Double> buildEqualSplits(double totalAmount,
                                               List<Long> participantUserIds,
                                               ExpenseGroup group,
                                               Map<Long, User> membersById) {
        List<User> participants;
        if (participantUserIds == null || participantUserIds.isEmpty()) {
            participants = List.copyOf(group.getMembers());
        } else {
            participants = participantUserIds.stream()
                    .distinct()
                    .map(id -> {
                        User member = membersById.get(id);
                        if (member == null) {
                            throw new BadRequestException("Participant user ID " + id + " is not in this group");
                        }
                        return member;
                    })
                    .toList();
        }

        if (participants.isEmpty()) {
            throw new BadRequestException("At least one participant is required for an equal split");
        }

        long totalPaise = BigDecimal.valueOf(totalAmount)
                .multiply(BigDecimal.valueOf(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValue();
        int count = participants.size();
        long basePaise = totalPaise / count;
        long remainderPaise = totalPaise % count;

        Map<User, Double> splits = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            long sharePaise = basePaise + (i < remainderPaise ? 1 : 0);
            splits.put(participants.get(i), sharePaise / 100.0);
        }
        return splits;
    }

    private Map<User, Double> buildExactSplits(double totalAmount,
                                               Map<Long, Double> exactSplits,
                                               Map<Long, User> membersById) {
        if (exactSplits == null || exactSplits.isEmpty()) {
            throw new BadRequestException("Exact splits map is required when splitType is EXACT");
        }

        Map<User, Double> splits = new LinkedHashMap<>();
        double splitSum = 0.0;

        for (Map.Entry<Long, Double> entry : exactSplits.entrySet()) {
            User member = membersById.get(entry.getKey());
            if (member == null) {
                throw new BadRequestException("Split user ID " + entry.getKey() + " is not a member of this group");
            }
            Double share = entry.getValue();
            if (share == null || share < 0.0) {
                throw new BadRequestException("Exact split amount for " + member.getName() + " must be non-negative");
            }
            double roundedShare = DebtSimplifierEngine.roundToTwoDecimals(share);
            if (roundedShare > 0.0) {
                splits.put(member, roundedShare);
                splitSum += roundedShare;
            }
        }

        if (splits.isEmpty()) {
            throw new BadRequestException("At least one member must have a positive split amount");
        }

        double diff = Math.abs(DebtSimplifierEngine.roundToTwoDecimals(splitSum) - totalAmount);
        if (diff > SPLIT_SUM_TOLERANCE) {
            throw new BadRequestException(String.format(
                    "Exact split amounts (₹%.2f) must sum up to total expense amount (₹%.2f)",
                    splitSum, totalAmount));
        }

        return splits;
    }
}
