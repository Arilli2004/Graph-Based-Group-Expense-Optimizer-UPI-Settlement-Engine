package com.splitgraph.controller.v2;

import com.splitgraph.dto.v2.ExpenseDtosV2.CreateExpenseV2Request;
import com.splitgraph.dto.v2.ExpenseDtosV2.ExpenseV2Response;
import com.splitgraph.dto.v2.ExpenseDtosV2.UpdateExpenseV2Request;
import com.splitgraph.security.UserPrincipal;
import com.splitgraph.service.ExpenseServiceV2;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v2/groups/{groupId}/expenses")
@SecurityRequirement(name = "bearerAuth")
public class ExpenseV2Controller {

    private final ExpenseServiceV2 expenseServiceV2;

    public ExpenseV2Controller(ExpenseServiceV2 expenseServiceV2) {
        this.expenseServiceV2 = expenseServiceV2;
    }

    @PostMapping
    public ResponseEntity<ExpenseV2Response> createExpense(@PathVariable Long groupId,
                                                           @Valid @RequestBody CreateExpenseV2Request request,
                                                           @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(expenseServiceV2.createExpense(groupId, request, principal));
    }

    @GetMapping
    public ResponseEntity<Page<ExpenseV2Response>> listExpenses(@PathVariable Long groupId,
                                                               @PageableDefault(size = 20) Pageable pageable,
                                                               @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(expenseServiceV2.listExpenses(groupId, pageable, principal));
    }

    @PatchMapping("/{expenseId}")
    public ResponseEntity<ExpenseV2Response> updateExpense(@PathVariable Long groupId,
                                                           @PathVariable Long expenseId,
                                                           @Valid @RequestBody UpdateExpenseV2Request request,
                                                           @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(expenseServiceV2.updateExpense(groupId, expenseId, request, principal));
    }

    @PostMapping("/{expenseId}/cancel")
    public ResponseEntity<ExpenseV2Response> cancelExpense(@PathVariable Long groupId,
                                                           @PathVariable Long expenseId,
                                                           @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(expenseServiceV2.cancelExpense(groupId, expenseId, principal));
    }
}
