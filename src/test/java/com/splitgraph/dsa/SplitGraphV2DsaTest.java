package com.splitgraph.dsa;

import com.splitgraph.dsa.engine.OptimizationResultV2;
import com.splitgraph.dsa.strategy.PaiseTransfer;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseCategory;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.SplitType;
import com.splitgraph.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SplitGraphV2DsaTest {

    private DebtSimplifierEngine engine;
    private ExpenseGroup group;
    private List<User> sixUsers;

    @BeforeEach
    void setUp() {
        engine = new DebtSimplifierEngine();
        group = new ExpenseGroup("V2 Benchmark Group");
        group.setId(99L);
        sixUsers = List.of(
                new User(1L, "U1", "u1@test.com", "u1@okaxis"),
                new User(2L, "U2", "u2@test.com", "u2@okaxis"),
                new User(3L, "U3", "u3@test.com", "u3@okaxis"),
                new User(4L, "U4", "u4@test.com", "u4@okaxis"),
                new User(5L, "U5", "u5@test.com", "u5@okaxis"),
                new User(6L, "U6", "u6@test.com", "u6@okaxis")
        );
    }

    @Test
    @DisplayName("Exact Backtracking and Bitmask DP strictly beat or match Greedy on partitionable debts")
    void exactAndBitmaskBeatOrMatchGreedyAndPreserveFinancialInvariants() {
        // Construct two independent zero-sum subsets:
        // Subset 1: U1=+600, U2=-400, U3=-200
        // Subset 2: U4=+1000, U5=-500, U6=-500 (Greedy matches U4(1000) with U5(500), U2(400), U6(500) potentially crossing subsets)
        User u1 = sixUsers.get(0), u2 = sixUsers.get(1), u3 = sixUsers.get(2);
        User u4 = sixUsers.get(3), u5 = sixUsers.get(4), u6 = sixUsers.get(5);

        Expense e1 = new Expense("Bill A", 600_00L, u1, group, SplitType.EXACT,
                ExpenseCategory.UTILITIES, null, 1L, Map.of(u2, 400_00L, u3, 200_00L));
        Expense e2 = new Expense("Bill B", 1000_00L, u4, group, SplitType.EXACT,
                ExpenseCategory.FOOD, null, 4L, Map.of(u5, 500_00L, u6, 500_00L));

        OptimizationResultV2 greedy = engine.optimizeV2(sixUsers, List.of(e1, e2), SettlementStrategyType.GREEDY, true);
        OptimizationResultV2 exact = engine.optimizeV2(sixUsers, List.of(e1, e2), SettlementStrategyType.EXACT, false);
        OptimizationResultV2 bitmask = engine.optimizeV2(sixUsers, List.of(e1, e2), SettlementStrategyType.BITMASK, false);

        assertEquals(4, exact.transfers().size());
        assertEquals(4, bitmask.transfers().size());
        assertTrue(exact.transfers().size() <= greedy.transfers().size());
        assertTrue(exact.exactOptimal());
        assertTrue(bitmask.exactOptimal());
        assertFalse(greedy.executionSteps().isEmpty());
        assertEquals(3, greedy.benchmarks().size());

        verifySettlementInvariants(greedy);
        verifySettlementInvariants(exact);
        verifySettlementInvariants(bitmask);
    }

    @Test
    @DisplayName("One-paise split invariant holds strictly for prime denominators without drift")
    void onePaisePrecisionInvariant() {
        User u1 = sixUsers.get(0), u2 = sixUsers.get(1), u3 = sixUsers.get(2);
        // ₹1.00 = 100 paise split across 3 users -> 34 + 33 + 33 = 100 paise
        Expense e = new Expense("One Rupee Chai", 100L, u1, group, SplitType.EQUAL,
                ExpenseCategory.FOOD, null, 1L, Map.of(u1, 34L, u2, 33L, u3, 33L));

        OptimizationResultV2 res = engine.optimizeV2(List.of(u1, u2, u3), List.of(e), SettlementStrategyType.EXACT, false);
        verifySettlementInvariants(res);
        assertEquals(2, res.transfers().size());
        assertEquals(66L, res.transfers().stream().mapToLong(PaiseTransfer::amountPaise).sum());
    }

    private void verifySettlementInvariants(OptimizationResultV2 result) {
        // Invariant 2: Sum of all net balances equals 0
        long netSum = result.netBalancesPaise().values().stream().mapToLong(Long::longValue).sum();
        assertEquals(0L, netSum, "Net balances must sum to 0 paise");

        // Invariant 3 & 4: Every transfer > 0 and debtor outflow == creditor inflow
        Map<User, Long> postBalances = new HashMap<>(result.netBalancesPaise());
        long totalTransferred = 0L;
        for (PaiseTransfer tx : result.transfers()) {
            assertTrue(tx.amountPaise() > 0L, "Every settlement amount must be strictly positive");
            totalTransferred += tx.amountPaise();
            postBalances.merge(tx.from(), tx.amountPaise(), Long::sum);
            postBalances.merge(tx.to(), -tx.amountPaise(), Long::sum);
        }

        long totalCredit = result.netBalancesPaise().values().stream().filter(v -> v > 0).mapToLong(Long::longValue).sum();
        assertEquals(totalCredit, totalTransferred, "Total debtor payments must equal total creditor receipts");

        // Invariant 5: Applying all proposed transfers settles every participant to 0 paise
        for (Long remaining : postBalances.values()) {
            assertEquals(0L, remaining, "All participants must reach 0 balance after applying transfers");
        }
    }
}
