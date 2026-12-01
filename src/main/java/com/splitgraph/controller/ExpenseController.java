package com.splitgraph.controller;

import com.splitgraph.dto.CreateExpenseRequest;
import com.splitgraph.dto.ExpenseResponse;
import com.splitgraph.dto.SimplifyResponse;
import com.splitgraph.service.ExpenseService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * REST endpoints for recording group expenses and retrieving simplified debt settlements.
 */
@RestController
@RequestMapping("/api/groups/{groupId}")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @PostMapping("/expenses")
    public ResponseEntity<ExpenseResponse> addExpense(@PathVariable Long groupId,
                                                      @Valid @RequestBody CreateExpenseRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(expenseService.addExpense(groupId, request));
    }

    @GetMapping("/expenses")
    public ResponseEntity<List<ExpenseResponse>> getExpenses(@PathVariable Long groupId) {
        return ResponseEntity.ok(expenseService.getGroupExpenses(groupId));
    }

    @DeleteMapping("/expenses/{expenseId}")
    public ResponseEntity<Void> deleteExpense(@PathVariable Long groupId,
                                              @PathVariable Long expenseId) {
        expenseService.deleteExpense(groupId, expenseId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/simplify")
    public ResponseEntity<SimplifyResponse> simplifyGroup(@PathVariable Long groupId) {
        return ResponseEntity.ok(expenseService.simplifyGroupDebts(groupId));
    }
}
