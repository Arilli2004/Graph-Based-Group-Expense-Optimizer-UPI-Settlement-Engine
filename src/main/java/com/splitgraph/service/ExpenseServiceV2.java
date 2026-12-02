package com.splitgraph.service;

import com.splitgraph.dto.UserDto;
import com.splitgraph.dto.v2.ExpenseDtosV2.CreateExpenseV2Request;
import com.splitgraph.dto.v2.ExpenseDtosV2.ExpenseSplitV2Dto;
import com.splitgraph.dto.v2.ExpenseDtosV2.ExpenseV2Response;
import com.splitgraph.dto.v2.ExpenseDtosV2.UpdateExpenseV2Request;
import com.splitgraph.exception.BadRequestException;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseCategory;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.ExpenseStatus;
import com.splitgraph.model.SplitType;
import com.splitgraph.model.User;
import com.splitgraph.repository.ExpenseGroupRepository;
import com.splitgraph.repository.ExpenseRepository;
import com.splitgraph.security.GroupAuthorizationService;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.util.MoneyUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * V2 Integer-Paise Expense Management Service supporting creation, editing,
 * cancellation, fraud scoring, audit logging, and real-time WebSocket updates.
 */
@Service
public class ExpenseServiceV2 {

    private final ExpenseGroupRepository groupRepository;
    private final ExpenseRepository expenseRepository;
    private final GroupAuthorizationService authorizationService;
    private final FraudDetectionService fraudDetectionService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    public ExpenseServiceV2(ExpenseGroupRepository groupRepository,
                            ExpenseRepository expenseRepository,
                            GroupAuthorizationService authorizationService,
                            FraudDetectionService fraudDetectionService,
                            AuditLogService auditLogService,
                            NotificationService notificationService) {
        this.groupRepository = groupRepository;
        this.expenseRepository = expenseRepository;
        this.authorizationService = authorizationService;
        this.fraudDetectionService = fraudDetectionService;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
    }

    @Transactional
    public ExpenseV2Response createExpense(Long groupId, CreateExpenseV2Request request, UserPrincipal principal) {
        authorizationService.requireWriteAccess(groupId, principal);
        ExpenseGroup group = groupRepository.findByIdWithMembers(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));

        long amountPaise = resolveAmountPaise(request.amountPaise(), request.amountRupees());
        Map<Long, User> membersById = indexMembers(group);
        User payer = resolvePayer(membersById, request.paidByUserId());

        Map<User, Long> splits = request.splitType() == SplitType.EQUAL
                ? buildEqualSplitsPaise(amountPaise, request.participantUserIds(), group, membersById)
                : buildExactSplitsPaise(amountPaise, request.exactSplitsPaise(), membersById);

        Expense expense = new Expense(
                request.description().trim(),
                amountPaise,
                payer,
                group,
                request.splitType(),
                request.category() != null ? request.category() : ExpenseCategory.GENERAL,
                request.notes() != null ? request.notes().trim() : null,
                principal.getId(),
                splits
        );
        expense = expenseRepository.save(expense);

        fraudDetectionService.evaluateExpenseCreation(expense, principal.getId());
        auditLogService.log(principal.getId(), principal.getEmail(), groupId,
                "EXPENSE_CREATED", "Expense", String.valueOf(expense.getId()),
                "Created expense '" + expense.getDescription() + "' (" + MoneyUtils.formatInr(amountPaise) + ")",
                null, null);

        notificationService.broadcastGroupEvent(
                group, principal.getId(), "EXPENSE_CREATED",
                "New Expense Added",
                payer.getName() + " added " + expense.getDescription() + " (" + MoneyUtils.formatInr(amountPaise) + ")",
                Map.of("expenseId", expense.getId(), "amountPaise", amountPaise)
        );

        return toDto(expense);
    }

    @Transactional
    public ExpenseV2Response updateExpense(Long groupId, Long expenseId,
                                           UpdateExpenseV2Request request, UserPrincipal principal) {
        authorizationService.requireWriteAccess(groupId, principal);
        ExpenseGroup group = groupRepository.findByIdWithMembers(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));
        Expense expense = expenseRepository.findByIdAndGroupId(expenseId, groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found: " + expenseId));

        if (expense.getStatus() == ExpenseStatus.CANCELLED) {
            throw new BadRequestException("Cannot edit a cancelled expense");
        }

        long previousAmount = expense.getAmountPaise();
        long newAmountPaise = request.amountPaise() != null ? request.amountPaise() : previousAmount;
        if (newAmountPaise <= 0L) {
            throw new BadRequestException("Expense amount must be at least 1 paisa");
        }

        Map<Long, User> membersById = indexMembers(group);
        User payer = resolvePayer(membersById, request.paidByUserId());
        Map<User, Long> splits = request.splitType() == SplitType.EQUAL
                ? buildEqualSplitsPaise(newAmountPaise, request.participantUserIds(), group, membersById)
                : buildExactSplitsPaise(newAmountPaise, request.exactSplitsPaise(), membersById);

        expense.setDescription(request.description().trim());
        expense.setAmountPaise(newAmountPaise);
        expense.setPaidBy(payer);
        expense.setSplitType(request.splitType());
        if (request.category() != null) {
            expense.setCategory(request.category());
        }
        expense.setNotes(request.notes() != null ? request.notes().trim() : null);
        expense.setPaiseSplits(splits);
        expense = expenseRepository.save(expense);

        fraudDetectionService.evaluateExpenseModification(expense, previousAmount, principal.getId(), "UPDATED");
        auditLogService.log(principal.getId(), principal.getEmail(), groupId,
                "EXPENSE_UPDATED", "Expense", String.valueOf(expenseId),
                "Updated expense '" + expense.getDescription() + "' to " + MoneyUtils.formatInr(newAmountPaise),
                null, null);

        notificationService.broadcastGroupEvent(
                group, principal.getId(), "EXPENSE_UPDATED",
                "Expense Updated",
                expense.getDescription() + " updated to " + MoneyUtils.formatInr(newAmountPaise),
                Map.of("expenseId", expenseId, "amountPaise", newAmountPaise)
        );

        return toDto(expense);
    }

    @Transactional
    public ExpenseV2Response cancelExpense(Long groupId, Long expenseId, UserPrincipal principal) {
        authorizationService.requireWriteAccess(groupId, principal);
        Expense expense = expenseRepository.findByIdAndGroupId(expenseId, groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Expense not found: " + expenseId));

        if (expense.getStatus() == ExpenseStatus.CANCELLED) {
            return toDto(expense);
        }

        expense.setStatus(ExpenseStatus.CANCELLED);
        expense = expenseRepository.save(expense);

        fraudDetectionService.evaluateExpenseModification(expense, expense.getAmountPaise(), principal.getId(), "CANCELLED");
        auditLogService.log(principal.getId(), principal.getEmail(), groupId,
                "EXPENSE_CANCELLED", "Expense", String.valueOf(expenseId),
                "Cancelled expense '" + expense.getDescription() + "'", null, null);

        notificationService.broadcastGroupEvent(
                expense.getGroup(), principal.getId(), "EXPENSE_CANCELLED",
                "Expense Cancelled",
                expense.getDescription() + " was cancelled",
                Map.of("expenseId", expenseId)
        );

        return toDto(expense);
    }

    @Transactional(readOnly = true)
    public Page<ExpenseV2Response> listExpenses(Long groupId, Pageable pageable, UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        return expenseRepository.findByGroupIdPaged(groupId, pageable).map(this::toDto);
    }

    public ExpenseV2Response toDto(Expense expense) {
        List<ExpenseSplitV2Dto> splitDtos = expense.getPaiseSplits().entrySet().stream()
                .map(e -> new ExpenseSplitV2Dto(
                        UserDto.from(e.getKey()),
                        e.getValue(),
                        MoneyUtils.paiseToRupees(e.getValue())))
                .toList();

        return new ExpenseV2Response(
                expense.getId(),
                expense.getGroup().getId(),
                expense.getDescription(),
                expense.getAmountPaise(),
                MoneyUtils.paiseToRupees(expense.getAmountPaise()),
                UserDto.from(expense.getPaidBy()),
                expense.getSplitType(),
                expense.getCategory(),
                expense.getStatus(),
                expense.getNotes(),
                expense.getReceiptId(),
                splitDtos,
                expense.getCreatedAt(),
                expense.getUpdatedAt()
        );
    }

    private long resolveAmountPaise(Long amountPaise, Double amountRupees) {
        if (amountPaise != null) {
            if (amountPaise <= 0L) {
                throw new BadRequestException("Amount must be at least 1 paisa");
            }
            return amountPaise;
        }
        if (amountRupees != null) {
            long converted = MoneyUtils.rupeesToPaise(amountRupees);
            if (converted <= 0L) {
                throw new BadRequestException("Amount must be greater than zero");
            }
            return converted;
        }
        throw new BadRequestException("Either amountPaise or amountRupees is required");
    }

    private Map<Long, User> indexMembers(ExpenseGroup group) {
        if (group.getMembers().isEmpty()) {
            throw new BadRequestException("Cannot record expenses in a group with no members");
        }
        return group.getMembers().stream()
                .collect(Collectors.toMap(User::getId, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }

    private User resolvePayer(Map<Long, User> membersById, Long paidByUserId) {
        User payer = membersById.get(paidByUserId);
        if (payer == null) {
            throw new BadRequestException("Payer user ID " + paidByUserId + " is not a member of this group");
        }
        return payer;
    }

    private Map<User, Long> buildEqualSplitsPaise(long totalPaise, List<Long> participantIds,
                                                  ExpenseGroup group, Map<Long, User> membersById) {
        List<User> participants = (participantIds == null || participantIds.isEmpty())
                ? List.copyOf(group.getMembers())
                : participantIds.stream()
                        .distinct()
                        .map(id -> {
                            User member = membersById.get(id);
                            if (member == null) {
                                throw new BadRequestException("Participant user ID " + id + " is not in this group");
                            }
                            return member;
                        })
                        .toList();

        if (participants.isEmpty()) {
            throw new BadRequestException("At least one participant is required");
        }

        int count = participants.size();
        long basePaise = totalPaise / count;
        long remainder = totalPaise % count;
        Map<User, Long> splits = new LinkedHashMap<>();
        for (int i = 0; i < count; i++) {
            long share = basePaise + (i < remainder ? 1L : 0L);
            if (share > 0L) {
                splits.put(participants.get(i), share);
            }
        }
        return splits;
    }

    private Map<User, Long> buildExactSplitsPaise(long totalPaise, Map<Long, Long> exactSplitsPaise,
                                                  Map<Long, User> membersById) {
        if (exactSplitsPaise == null || exactSplitsPaise.isEmpty()) {
            throw new BadRequestException("exactSplitsPaise map is required when splitType is EXACT");
        }
        Map<User, Long> splits = new LinkedHashMap<>();
        long sum = 0L;
        for (Map.Entry<Long, Long> entry : exactSplitsPaise.entrySet()) {
            User member = membersById.get(entry.getKey());
            if (member == null) {
                throw new BadRequestException("Split user ID " + entry.getKey() + " is not in this group");
            }
            Long share = entry.getValue();
            if (share == null || share < 0L) {
                throw new BadRequestException("Split share must be non-negative");
            }
            if (share > 0L) {
                splits.put(member, share);
                sum += share;
            }
        }
        if (sum != totalPaise) {
            throw new BadRequestException("Exact split sum (" + MoneyUtils.formatInr(sum)
                    + ") must equal total expense amount (" + MoneyUtils.formatInr(totalPaise) + ")");
        }
        return splits;
    }
}
