package com.splitgraph.controller.v2;

import com.splitgraph.dsa.simulator.WhatIfSimulatorService;
import com.splitgraph.dto.v2.OptimizationDtosV2.CycleReportResponse;
import com.splitgraph.dto.v2.OptimizationDtosV2.OptimizationPlanResponse;
import com.splitgraph.dto.v2.OptimizationDtosV2.RunOptimizationRequest;
import com.splitgraph.dto.v2.SimulationRequest;
import com.splitgraph.dto.v2.SimulationResponse;
import com.splitgraph.exception.ResourceNotFoundException;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.PaymentStatus;
import com.splitgraph.model.Settlement;
import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.repository.ExpenseGroupRepository;
import com.splitgraph.repository.ExpenseRepository;
import com.splitgraph.repository.SettlementRepository;
import com.splitgraph.security.GroupAuthorizationService;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.service.OptimizationServiceV2;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v2/groups/{groupId}/optimization")
@SecurityRequirement(name = "bearerAuth")
public class OptimizationV2Controller {

    private final OptimizationServiceV2 optimizationService;
    private final WhatIfSimulatorService simulatorService;
    private final GroupAuthorizationService authorizationService;
    private final ExpenseGroupRepository groupRepository;
    private final ExpenseRepository expenseRepository;
    private final SettlementRepository settlementRepository;

    public OptimizationV2Controller(OptimizationServiceV2 optimizationService,
                                    WhatIfSimulatorService simulatorService,
                                    GroupAuthorizationService authorizationService,
                                    ExpenseGroupRepository groupRepository,
                                    ExpenseRepository expenseRepository,
                                    SettlementRepository settlementRepository) {
        this.optimizationService = optimizationService;
        this.simulatorService = simulatorService;
        this.authorizationService = authorizationService;
        this.groupRepository = groupRepository;
        this.expenseRepository = expenseRepository;
        this.settlementRepository = settlementRepository;
    }

    @PostMapping("/run")
    public ResponseEntity<OptimizationPlanResponse> runOptimization(@PathVariable Long groupId,
                                                                    @RequestBody(required = false) RunOptimizationRequest request,
                                                                    @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(optimizationService.runOptimization(groupId, request, principal));
    }

    @GetMapping("/plans")
    public ResponseEntity<List<OptimizationPlanResponse>> listPlans(@PathVariable Long groupId,
                                                                    @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(optimizationService.listPlans(groupId, principal));
    }

    @GetMapping("/graph")
    public ResponseEntity<OptimizationPlanResponse> getGraph(@PathVariable Long groupId,
                                                             @RequestParam(defaultValue = "GREEDY") SettlementStrategyType strategy,
                                                             @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(optimizationService.getGraphSnapshot(groupId, strategy, principal));
    }

    @GetMapping("/cycles")
    public ResponseEntity<CycleReportResponse> getCycles(@PathVariable Long groupId,
                                                         @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(optimizationService.getCycleReport(groupId, principal));
    }

    @PostMapping("/simulate")
    public ResponseEntity<SimulationResponse> simulate(@PathVariable Long groupId,
                                                       @RequestBody SimulationRequest request,
                                                       @AuthenticationPrincipal UserPrincipal principal) {
        authorizationService.requireMembership(groupId, principal);
        ExpenseGroup group = groupRepository.findByIdWithMembers(groupId)
                .orElseThrow(() -> new ResourceNotFoundException("Group not found: " + groupId));
        List<Expense> expenses = expenseRepository.findByGroupIdWithDetails(groupId);
        List<Settlement> confirmed = settlementRepository.findByGroupIdAndStatusWithUsers(groupId, PaymentStatus.CONFIRMED);
        return ResponseEntity.ok(simulatorService.simulate(group, expenses, confirmed, request));
    }
}
