package com.splitgraph.dsa;

import com.splitgraph.dto.DebtCycleDto;
import com.splitgraph.dto.SimplifyResponse;
import com.splitgraph.dto.TransactionDto;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.SplitType;
import com.splitgraph.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DebtSimplifierEngineTest {

    private DebtSimplifierEngine engine;
    private ExpenseGroup group;
    private User alice;
    private User bob;
    private User charlie;
    private User diana;

    @BeforeEach
    void setUp() {
        engine = new DebtSimplifierEngine();
        group = new ExpenseGroup("Test Roommates");
        group.setId(1L);

        alice = new User(1L, "Alice Roy", "alice@example.com", "alice@okaxis");
        bob = new User(2L, "Bob Nair", "bob@example.com", "bob@okicici");
        charlie = new User(3L, "Charlie Das", "charlie@example.com", "charlie@ybl");
        diana = new User(4L, "Diana Sen", "diana@example.com", "diana@oksbi");
    }

    @Test
    @DisplayName("Cancels a 3-person circular debt (A -> B -> C -> A) into 0 transactions and detects DFS cycle")
    void circularDebtCancelsToZeroTransactions() {
        // Bob owes Alice 500, Charlie owes Bob 500, Alice owes Charlie 500 -> A->C->B->A / B->A->C->B
        Expense e1 = new Expense("Dinner", 500.0, alice, group, SplitType.EXACT, Map.of(bob, 500.0));
        Expense e2 = new Expense("Cab", 500.0, bob, group, SplitType.EXACT, Map.of(charlie, 500.0));
        Expense e3 = new Expense("Tickets", 500.0, charlie, group, SplitType.EXACT, Map.of(alice, 500.0));

        SimplifyResponse response = engine.simplify(
                group.getId(),
                group.getGroupName(),
                List.of(alice, bob, charlie),
                List.of(e1, e2, e3)
        );

        assertEquals(3, response.rawDebtEdges().size(), "All 3 raw directed edges should be visible before simplification");
        assertEquals(1, response.detectedCycles().size(), "DFS should detect the circular debt cycle");
        DebtCycleDto cycle = response.detectedCycles().get(0);
        assertEquals(500.0, cycle.bottleneckAmount(), 0.001);
        assertEquals(4, cycle.cycleNodeNames().size(), "Cycle path closes back to start node");

        assertTrue(response.simplifiedTransactions().isEmpty(), "Circular debt should cancel to 0 transactions");
        assertEquals(0, response.simplifiedTransactionCount());
        assertEquals(3, response.transactionsSaved());
        response.netBalances().forEach(bal -> assertEquals(0.0, bal.netBalance(), 0.001));
    }

    @Test
    @DisplayName("Simplifies complex multi-person overlapping expenses into minimum transactions with UPI links")
    void simplifiesComplexMultiPersonSplitsAndGeneratesUpiLinks() {
        // Replicates overlapping roommate expenses with partial cycle + multiple creditors/debtors
        Expense e1 = new Expense("WiFi & Power", 1200.0, bob, group, SplitType.EQUAL,
                Map.of(alice, 300.0, bob, 300.0, charlie, 300.0, diana, 300.0));
        Expense e2 = new Expense("Biryani", 1000.0, charlie, group, SplitType.EXACT,
                Map.of(bob, 600.0, charlie, 200.0, diana, 200.0));
        Expense e3 = new Expense("Groceries", 1200.0, alice, group, SplitType.EXACT,
                Map.of(charlie, 600.0, alice, 300.0, diana, 300.0));
        Expense e4 = new Expense("Water", 800.0, diana, group, SplitType.EQUAL,
                Map.of(alice, 200.0, bob, 200.0, charlie, 200.0, diana, 200.0));
        Expense e5 = new Expense("Movie", 500.0, bob, group, SplitType.EXACT,
                Map.of(alice, 300.0, bob, 200.0));

        SimplifyResponse response = engine.simplify(
                group.getId(),
                group.getGroupName(),
                List.of(alice, bob, charlie, diana),
                List.of(e1, e2, e3, e4, e5)
        );

        // Net balances: Alice +100, Bob +400, Charlie -300, Diana -200
        assertEquals(5, response.rawTransactionCount());
        assertFalse(response.detectedCycles().isEmpty(), "DFS should detect the Alice -> Bob -> Charlie -> Alice cycle");
        assertEquals(3, response.simplifiedTransactionCount(), "4 participants with non-zero balances settle in <= 3 transactions");
        assertEquals(2, response.transactionsSaved());

        double totalSettled = response.simplifiedTransactions().stream()
                .mapToDouble(TransactionDto::amount)
                .sum();
        assertEquals(500.0, totalSettled, 0.001, "Total settled cash flow should equal total positive net credit (100 + 400)");

        for (TransactionDto tx : response.simplifiedTransactions()) {
            assertTrue(tx.amount() >= 0.01);
            assertTrue(tx.upiLink().startsWith("upi://pay?pa=" + tx.to().upiId()),
                    "UPI link must follow upi://pay?pa=<upiId> scheme");
            assertTrue(tx.upiLink().contains("&cu=INR"));
            assertTrue(tx.upiLink().contains("pn=" + tx.to().name().replace(" ", "%20")));
        }
    }

    @Test
    @DisplayName("Handles floating-point precision edge case (INR 100 split 3 ways) without drift or phantom pennies")
    void handlesFloatingPointPrecisionForThreeWayHundredSplit() {
        // Case 1: Exact paise distribution (33.34 + 33.33 + 33.33 = 100.00)
        Expense exactPaiseSplit = new Expense("Auto Rickshaw", 100.0, alice, group, SplitType.EQUAL,
                Map.of(alice, 33.34, bob, 33.33, charlie, 33.33));

        SimplifyResponse exactResp = engine.simplify(
                group.getId(),
                group.getGroupName(),
                List.of(alice, bob, charlie),
                List.of(exactPaiseSplit)
        );

        assertEquals(2, exactResp.simplifiedTransactions().size());
        double totalPaidToAlice = exactResp.simplifiedTransactions().stream()
                .mapToDouble(TransactionDto::amount)
                .sum();
        assertEquals(66.66, totalPaidToAlice, 0.0001);
        exactResp.simplifiedTransactions().forEach(tx -> assertEquals(33.33, tx.amount(), 0.0001));

        // Case 2: Raw repeating binary double 100.0 / 3.0 across 3 users
        double rawThird = 100.0 / 3.0;
        Expense repeatingDoubleSplit = new Expense("Tea & Samosa", 100.0, alice, group, SplitType.EQUAL,
                Map.of(alice, rawThird, bob, rawThird, charlie, rawThird));

        SimplifyResponse rawResp = engine.simplify(
                group.getId(),
                group.getGroupName(),
                List.of(alice, bob, charlie),
                List.of(repeatingDoubleSplit)
        );

        assertEquals(2, rawResp.simplifiedTransactions().size());
        rawResp.simplifiedTransactions().forEach(tx -> {
            assertEquals(33.33, tx.amount(), 0.0001);
            assertTrue(tx.upiLink().contains("am=33.33"));
        });
    }

    @Test
    @DisplayName("Produces empty edges and transactions when group has no expenses")
    void emptyExpensesReturnsZeroTransactions() {
        SimplifyResponse response = engine.simplify(
                group.getId(),
                group.getGroupName(),
                List.of(alice, bob),
                List.of()
        );

        assertTrue(response.rawDebtEdges().isEmpty());
        assertTrue(response.detectedCycles().isEmpty());
        assertTrue(response.simplifiedTransactions().isEmpty());
        assertEquals(0.0, response.totalGroupSpend(), 0.001);
    }
}
