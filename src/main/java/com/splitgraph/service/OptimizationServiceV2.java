package com.splitgraph.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.splitgraph.dsa.DebtSimplifierEngine;
import com.splitgraph.dsa.engine.OptimizationResultV2;
import com.splitgraph.dsa.strategy.AlgorithmStep;
import com.splitgraph.dsa.strategy.PaiseTransfer;
import com.splitgraph.dto.DebtCycleDto;
import com.splitgraph.dto.UserDto;
import com.splitgraph.dto.v2.OptimizationDtosV2.BalanceV2Dto;
import com.splitgraph.dto.v2.OptimizationDtosV2.CycleReportResponse;
import com.splitgraph.dto.v2.OptimizationDtosV2.GraphEdgeV2Dto;
import com.splitgraph.dto.v2.OptimizationDtosV2.OptimizationPlanResponse;
import com.splitgraph.dto.v2.OptimizationDtosV2.RunOptimizationRequest;
import com.splitgraph.dto.v2.OptimizationDtosV2.SettlementItemV2Dto;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.PaymentStatus;
import com.splitgraph.model.Settlement;
import com.splitgraph.model.SettlementPlan;
import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.repository.ExpenseGroupRepository;
import com.splitgraph.repository.ExpenseRepository;
import com.splitgraph.repository.SettlementPlanRepository;
import com.splitgraph.repository.SettlementRepository;
import com.splitgraph.security.GroupAuthorizationService;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.util.MoneyUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class OptimizationServiceV2 {

    private final ExpenseGroupRepository groupRepository;
    private final ExpenseRepository expenseRepository;
    private final SettlementPlanRepository planRepository;
    private final SettlementRepository settlementRepository;
    private final DebtSimplifierEngine engine;
    private final GroupAuthorizationService authorizationService;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    public OptimizationServiceV2(ExpenseGroupRepository groupRepository,
                                 ExpenseRepository expenseRepository,
                                 SettlementPlanRepository planRepository,
                                 SettlementRepository settlementRepository,
                                 DebtSimplifierEngine engine,
                                 GroupAuthorizationService authorizationService,
                                 AuditLogService auditLogService,
                                 NotificationService notificationService,
                                 ObjectMapper objectMapper) {
        this.groupRepository = groupRepository;
        this.expenseRepository = expenseRepository;
        this.planRepository = planRepository;
        this.settlementRepository = settlementRepository;
        this.engine = engine;
        this.authorizationService = authorizationService;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public OptimizationPlanResponse runOptimization(Long groupId, RunOptimizationRequest request, UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        ExpenseGroup group = groupRepository.findByIdWithMembers(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));
        List<Expense> expenses = expenseRepository.findByGroupIdWithDetails(groupId);
        List<Settlement> confirmedSettlements =
                settlementRepository.findByGroupIdAndStatusWithUsers(groupId, PaymentStatus.CONFIRMED);

        SettlementStrategyType strategy = request != null && request.strategy() != null
                ? request.strategy()
                : SettlementStrategyType.GREEDY;
        boolean persistPlan = request == null || request.persistPlan() == null || request.persistPlan();
        boolean includeBenchmarks = request == null || request.includeBenchmarks() == null || request.includeBenchmarks();

        OptimizationResultV2 result = engine.optimizeV2(
                group.getMembers(), expenses, confirmedSettlements, strategy, includeBenchmarks);

        Long planId = null;
        Instant createdAt = Instant.now();
        List<SettlementItemV2Dto> settlementItems = new ArrayList<>();

        if (persistPlan) {
            // Supersede any stale PENDING/INITIATED settlements from earlier plans to prevent double-payment
            for (Settlement stale : settlementRepository.findOpenPendingByGroupIdForUpdate(groupId)) {
                stale.setStatus(PaymentStatus.FAILED);
                stale.setDisputeReason("Superseded by newly generated settlement plan");
                settlementRepository.save(stale);
            }
            SettlementPlan plan = new SettlementPlan(
                    group,
                    result.strategy(),
                    result.exactOptimal(),
                    result.executionTimeNanos(),
                    result.iterations(),
                    result.rawDebtEdges().size(),
                    result.transfers().size(),
                    result.detectedCycles().size(),
                    result.totalVolumePaise(),
                    toJson(result.detectedCycles()),
                    toJson(result.executionSteps()),
                    principal.getId()
            );
            plan = planRepository.save(plan);
            planId = plan.getId();
            createdAt = plan.getCreatedAt();

            for (int i = 0; i < result.transfers().size(); i++) {
                PaiseTransfer tx = result.transfers().get(i);
                String ref = "SG-" + plan.getId() + "-" + (i + 1);
                String upiLink = engine.generateUpiDeepLink(tx.to(), tx.amountPaise(), ref);
                Settlement settlement = settlementRepository.save(
                        new Settlement(plan, group, tx.from(), tx.to(), tx.amountPaise(), upiLink)
                );
                settlementItems.add(new SettlementItemV2Dto(
                        settlement.getId(),
                        UserDto.from(tx.from()),
                        UserDto.from(tx.to()),
                        tx.amountPaise(),
                        MoneyUtils.paiseToRupees(tx.amountPaise()),
                        settlement.getStatus(),
                        upiLink,
                        settlement.getPaymentReference()
                ));
            }

            auditLogService.log(principal.getId(), principal.getEmail(), groupId,
                    "OPTIMIZATION_EXECUTED", "SettlementPlan", String.valueOf(plan.getId()),
                    "Executed " + strategy + " optimization (" + result.transfers().size() + " transfers)",
                    null, null);

            notificationService.broadcastGroupEvent(
                    group, principal.getId(), "OPTIMIZATION_RUN",
                    "Settlement Plan Updated",
                    strategy + " reduced " + result.rawDebtEdges().size() + " edges to " + result.transfers().size() + " transfers",
                    Map.of("planId", plan.getId(), "strategy", strategy.name())
            );
        } else {
            for (PaiseTransfer tx : result.transfers()) {
                settlementItems.add(new SettlementItemV2Dto(
                        null,
                        UserDto.from(tx.from()),
                        UserDto.from(tx.to()),
                        tx.amountPaise(),
                        MoneyUtils.paiseToRupees(tx.amountPaise()),
                        com.splitgraph.model.PaymentStatus.PENDING,
                        engine.generateUpiDeepLink(tx.to(), tx.amountPaise(), null),
                        null
                ));
            }
        }

        return buildResponse(planId, group, result, settlementItems, createdAt);
    }

    @Transactional(readOnly = true)
    public OptimizationPlanResponse getGraphSnapshot(Long groupId, SettlementStrategyType strategyType, UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        ExpenseGroup group = groupRepository.findByIdWithMembers(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));
        List<Expense> expenses = expenseRepository.findByGroupIdWithDetails(groupId);
        List<Settlement> confirmedSettlements =
                settlementRepository.findByGroupIdAndStatusWithUsers(groupId, PaymentStatus.CONFIRMED);

        SettlementStrategyType strategy = strategyType != null ? strategyType : SettlementStrategyType.GREEDY;
        OptimizationResultV2 result = engine.optimizeV2(
                group.getMembers(), expenses, confirmedSettlements, strategy, true);

        List<Settlement> existingLatest = planRepository.findFirstByGroupIdOrderByCreatedAtDesc(groupId)
                .map(plan -> settlementRepository.findByPlanIdWithUsers(plan.getId()))
                .orElse(List.of());

        List<SettlementItemV2Dto> items = result.transfers().stream()
                .map(tx -> {
                    Settlement matched = existingLatest.stream()
                            .filter(s -> s.getStatus() != PaymentStatus.CONFIRMED
                                    && s.getStatus() != PaymentStatus.FAILED
                                    && s.getPayer().getId().equals(tx.from().getId())
                                    && s.getReceiver().getId().equals(tx.to().getId())
                                    && s.getAmountPaise() == tx.amountPaise())
                            .findFirst()
                            .orElse(null);
                    return new SettlementItemV2Dto(
                            matched != null ? matched.getId() : null,
                            UserDto.from(tx.from()),
                            UserDto.from(tx.to()),
                            tx.amountPaise(),
                            MoneyUtils.paiseToRupees(tx.amountPaise()),
                            matched != null ? matched.getStatus() : PaymentStatus.PENDING,
                            matched != null ? matched.getUpiDeepLink()
                                    : engine.generateUpiDeepLink(tx.to(), tx.amountPaise(), null),
                            matched != null ? matched.getPaymentReference() : null
                    );
                })
                .toList();

        return buildResponse(
                existingLatest.isEmpty() ? null : existingLatest.get(0).getPlan().getId(),
                group, result, items, Instant.now());
    }

    @Transactional(readOnly = true)
    public List<OptimizationPlanResponse> listPlans(Long groupId, UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        ExpenseGroup group = groupRepository.findByIdWithMembers(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));
        return planRepository.findByGroupIdOrderByCreatedAtDesc(groupId).stream()
                .map(plan -> {
                    List<SettlementItemV2Dto> items = settlementRepository.findByPlanIdWithUsers(plan.getId()).stream()
                            .map(s -> new SettlementItemV2Dto(
                                    s.getId(), UserDto.from(s.getPayer()), UserDto.from(s.getReceiver()),
                                    s.getAmountPaise(), MoneyUtils.paiseToRupees(s.getAmountPaise()),
                                    s.getStatus(), s.getUpiDeepLink(), s.getPaymentReference()))
                            .toList();
                    List<DebtCycleDto> cycles = fromJson(plan.getCyclesJson(), new TypeReference<>() {});
                    List<AlgorithmStep> steps = fromJson(plan.getStepsJson(), new TypeReference<>() {});
                    double ms = Math.round((plan.getExecutionTimeNanos() / 1_000_000.0) * 1000.0) / 1000.0;
                    return new OptimizationPlanResponse(
                            plan.getId(), group.getId(), group.getGroupName(), plan.getStrategy(),
                            plan.isExactOptimal(), plan.getExecutionTimeNanos(), ms, plan.getIterations(),
                            plan.getRawEdgeCount(), plan.getMinimizedCount(),
                            Math.max(0, plan.getRawEdgeCount() - plan.getMinimizedCount()),
                            plan.getTotalVolumePaise(), MoneyUtils.paiseToRupees(plan.getTotalVolumePaise()),
                            List.of(), cycles, List.of(), items, steps, List.of(), plan.getCreatedAt()
                    );
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public CycleReportResponse getCycleReport(Long groupId, UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        ExpenseGroup group = groupRepository.findByIdWithMembers(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));
        List<Expense> expenses = expenseRepository.findByGroupIdWithDetails(groupId);
        List<Settlement> confirmedSettlements =
                settlementRepository.findByGroupIdAndStatusWithUsers(groupId, PaymentStatus.CONFIRMED);
        OptimizationResultV2 result = engine.optimizeV2(
                group.getMembers(), expenses, confirmedSettlements, SettlementStrategyType.GREEDY, false);
        long bottleneckPaise = result.detectedCycles().stream()
                .mapToLong(c -> MoneyUtils.rupeesToPaise(c.bottleneckAmount()))
                .sum();
        return new CycleReportResponse(groupId, result.detectedCycles().size(), bottleneckPaise, result.detectedCycles());
    }

    private OptimizationPlanResponse buildResponse(Long planId, ExpenseGroup group,
                                                 OptimizationResultV2 result,
                                                 List<SettlementItemV2Dto> settlementItems,
                                                 Instant createdAt) {
        List<GraphEdgeV2Dto> edges = result.rawDebtEdges().stream()
                .map(e -> new GraphEdgeV2Dto(
                        UserDto.from(e.from()),
                        UserDto.from(e.to()),
                        e.amountPaise(),
                        MoneyUtils.paiseToRupees(e.amountPaise())))
                .toList();

        List<BalanceV2Dto> balances = result.netBalancesPaise().entrySet().stream()
                .map(e -> {
                    long paise = e.getValue();
                    String status = paise > 0L ? "CREDITOR" : (paise < 0L ? "DEBTOR" : "SETTLED");
                    return new BalanceV2Dto(UserDto.from(e.getKey()), paise, MoneyUtils.paiseToRupees(paise), status);
                })
                .toList();

        double ms = Math.round((result.executionTimeNanos() / 1_000_000.0) * 1000.0) / 1000.0;
        int rawCount = edges.size();
        int minCount = settlementItems.size();
        return new OptimizationPlanResponse(
                planId,
                group.getId(),
                group.getGroupName(),
                result.strategy(),
                result.exactOptimal(),
                result.executionTimeNanos(),
                ms,
                result.iterations(),
                rawCount,
                minCount,
                Math.max(0, rawCount - minCount),
                result.totalVolumePaise(),
                MoneyUtils.paiseToRupees(result.totalVolumePaise()),
                edges,
                result.detectedCycles(),
                balances,
                settlementItems,
                result.executionSteps(),
                result.benchmarks(),
                createdAt
        );
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "[]";
        }
    }

    private <T> List<T> fromJson(String json, TypeReference<List<T>> ref) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, ref);
        } catch (Exception e) {
            return List.of();
        }
    }
}
