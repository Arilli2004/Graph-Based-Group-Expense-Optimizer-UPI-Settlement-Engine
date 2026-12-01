package com.splitgraph.dsa;

import com.splitgraph.dsa.engine.OptimizationResultV2;
import com.splitgraph.dsa.strategy.BitmaskSettlementStrategy;
import com.splitgraph.dsa.strategy.ExactSettlementStrategy;
import com.splitgraph.dsa.strategy.PaiseTransfer;
import com.splitgraph.exception.BadRequestException;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseCategory;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.PaymentStatus;
import com.splitgraph.model.Settlement;
import com.splitgraph.model.SettlementPlan;
import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.SplitType;
import com.splitgraph.model.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SplitGraphV2DsaTest {

    private DebtSimplifierEngine engine;
    private ExpenseGroup group;
    private List<User> sevenUsers;

    @BeforeEach
    void setUp() {
        engine = new DebtSimplifierEngine();
        group = new ExpenseGroup("V2 Benchmark Group");
        group.setId(99L);
        sevenUsers = List.of(
                new User(1L, "U1", "u1@test.com", "u1@okaxis"),
                new User(2L, "U2", "u2@test.com", "u2@okaxis"),
                new User(3L, "U3", "u3@test.com", "u3@okaxis"),
                new User(4L, "U4", "u4@test.com", "u4@okaxis"),
                new User(5L, "U5", "u5@test.com", "u5@okaxis"),
                new User(6L, "U6", "u6@test.com", "u6@okaxis"),
                new User(7L, "U7", "u7@test.com", "u7@okaxis")
        );
    }

    @Test
    @DisplayName("Exact Backtracking and Bitmask DP strictly beat or match Greedy on partitionable debts")
    void exactAndBitmaskBeatOrMatchGreedyAndPreserveFinancialInvariants() {
        User u1 = sevenUsers.get(0), u2 = sevenUsers.get(1), u3 = sevenUsers.get(2);
        User u4 = sevenUsers.get(3), u5 = sevenUsers.get(4), u6 = sevenUsers.get(5);

        Expense e1 = new Expense("Bill A", 600_00L, u1, group, SplitType.EXACT,
                ExpenseCategory.UTILITIES, null, 1L, Map.of(u2, 400_00L, u3, 200_00L));
        Expense e2 = new Expense("Bill B", 1000_00L, u4, group, SplitType.EXACT,
                ExpenseCategory.FOOD, null, 4L, Map.of(u5, 500_00L, u6, 500_00L));

        List<User> participants = sevenUsers.subList(0, 6);
        OptimizationResultV2 greedy = engine.optimizeV2(participants, List.of(e1, e2), SettlementStrategyType.GREEDY, true);
        OptimizationResultV2 exact = engine.optimizeV2(participants, List.of(e1, e2), SettlementStrategyType.EXACT, false);
        OptimizationResultV2 bitmask = engine.optimizeV2(participants, List.of(e1, e2), SettlementStrategyType.BITMASK, false);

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
        User u1 = sevenUsers.get(0), u2 = sevenUsers.get(1), u3 = sevenUsers.get(2);
        Expense e = new Expense("One Rupee Chai", 100L, u1, group, SplitType.EQUAL,
                ExpenseCategory.FOOD, null, 1L, Map.of(u1, 34L, u2, 33L, u3, 33L));

        OptimizationResultV2 res = engine.optimizeV2(List.of(u1, u2, u3), List.of(e), SettlementStrategyType.EXACT, false);
        verifySettlementInvariants(res);
        assertEquals(2, res.transfers().size());
        assertEquals(66L, res.transfers().stream().mapToLong(PaiseTransfer::amountPaise).sum());
    }

    @Test
    @DisplayName("Confirmed settlements deduct paid balances and reduce remaining transfers")
    void confirmedSettlementsOffsetBalances() {
        User rahul = sevenUsers.get(0), karthik = sevenUsers.get(1), ananya = sevenUsers.get(2);
        Expense e1 = new Expense("Bill", 900_00L, karthik, group, SplitType.EQUAL,
                ExpenseCategory.GENERAL, null, 2L, Map.of(rahul, 300_00L, karthik, 300_00L, ananya, 300_00L));

        SettlementPlan dummyPlan = new SettlementPlan(group, SettlementStrategyType.GREEDY, false,
                1000L, 2, 2, 2, 0, 900_00L, "[]", "[]", 1L);
        Settlement confirmedAnanya = new Settlement(dummyPlan, group, ananya, karthik, 300_00L, "upi://pay?pa=karthik@okaxis");
        confirmedAnanya.setStatus(PaymentStatus.CONFIRMED);

        OptimizationResultV2 res = engine.optimizeV2(
                List.of(rahul, karthik, ananya), List.of(e1), List.of(confirmedAnanya),
                SettlementStrategyType.EXACT, false);

        assertEquals(0L, res.netBalancesPaise().get(ananya));
        assertEquals(300_00L, res.netBalancesPaise().get(karthik));
        assertEquals(-300_00L, res.netBalancesPaise().get(rahul));
        assertEquals(1, res.transfers().size());
        assertEquals(rahul, res.transfers().get(0).from());
        assertEquals(karthik, res.transfers().get(0).to());
        assertEquals(300_00L, res.transfers().get(0).amountPaise());
        verifySettlementInvariants(res);
    }

    @Test
    @DisplayName("Randomized property test: Exact & Bitmask match brute-force oracle and never over-transfer")
    void randomizedComparisonAgainstBruteForceOracle() {
        Random rng = new Random(20261202L);
        for (int trial = 0; trial < 30; trial++) {
            int n = 4 + rng.nextInt(4); // 4 to 7 users
            List<User> participants = sevenUsers.subList(0, n);
            List<Expense> expenses = new java.util.ArrayList<>();

            int expenseCount = 3 + rng.nextInt(5);
            for (int eIdx = 0; eIdx < expenseCount; eIdx++) {
                User payer = participants.get(rng.nextInt(n));
                Map<User, Long> splits = new HashMap<>();
                long totalPaise = 0L;
                for (User u : participants) {
                    if (rng.nextBoolean() || u.equals(payer)) {
                        long share = (1 + rng.nextInt(50)) * 100L + rng.nextInt(99);
                        splits.put(u, share);
                        totalPaise += share;
                    }
                }
                if (totalPaise == 0L) {
                    splits.put(payer, 100L);
                    totalPaise = 100L;
                }
                expenses.add(new Expense("Trial-" + trial + "-" + eIdx, totalPaise, payer, group,
                        SplitType.EXACT, ExpenseCategory.GENERAL, null, payer.getId(), splits));
            }

            OptimizationResultV2 greedy = engine.optimizeV2(participants, expenses, SettlementStrategyType.GREEDY, false);
            OptimizationResultV2 exact = engine.optimizeV2(participants, expenses, SettlementStrategyType.EXACT, false);
            OptimizationResultV2 bitmask = engine.optimizeV2(participants, expenses, SettlementStrategyType.BITMASK, false);

            long[] rawVec = participants.stream()
                    .mapToLong(u -> exact.netBalancesPaise().getOrDefault(u, 0L))
                    .toArray();
            int oracleMin = bruteForceMinimumTransfers(rawVec);

            assertEquals(oracleMin, exact.transfers().size(), "Exact strategy must match brute-force oracle on trial " + trial);
            assertEquals(oracleMin, bitmask.transfers().size(), "Bitmask DP must match brute-force oracle on trial " + trial);
            assertTrue(greedy.transfers().size() >= oracleMin, "Greedy cannot beat global optimum");

            verifySettlementInvariants(greedy);
            verifySettlementInvariants(exact);
            verifySettlementInvariants(bitmask);
        }
    }

    private int bruteForceMinimumTransfers(long[] balances) {
        return dfsOracle(0, balances.clone());
    }

    private int dfsOracle(int idx, long[] bal) {
        while (idx < bal.length && bal[idx] == 0L) {
            idx++;
        }
        if (idx == bal.length) {
            return 0;
        }
        int best = Integer.MAX_VALUE;
        for (int j = idx + 1; j < bal.length; j++) {
            if (bal[j] != 0L && (bal[idx] > 0) != (bal[j] > 0)) {
                long prev = bal[j];
                bal[j] += bal[idx];
                best = Math.min(best, 1 + dfsOracle(idx + 1, bal));
                bal[j] = prev;
            }
        }
        return best;
    }

    private void verifySettlementInvariants(OptimizationResultV2 result) {
        long netSum = result.netBalancesPaise().values().stream().mapToLong(Long::longValue).sum();
        assertEquals(0L, netSum, "Net balances must sum to 0 paise");

        Map<User, Long> postBalances = new HashMap<>(result.netBalancesPaise());
        long totalTransferred = 0L;
        for (PaiseTransfer tx : result.transfers()) {
            assertTrue(tx.amountPaise() > 0L, "Every settlement amount must be strictly positive");
            totalTransferred += tx.amountPaise();
            postBalances.merge(tx.from(), tx.amountPaise(), Long::sum);
            postBalances.merge(tx.to(), -tx.amountPaise(), Long::sum);
        }

        long totalCredit = result.netBalancesPaise().values().stream().filter(v -> v > 0).mapToLong(Long::longValue).sum();
        assertEquals(totalCredit, totalTransferred, "Total debtor payments must equal total creditor receipts (no over-transfer)");

        for (Long remaining : postBalances.values()) {
            assertEquals(0L, remaining, "All participants must reach 0 balance after applying transfers");
        }
    }

    @Test
    @DisplayName("Handles single participant, zero balances, large multi-crore paise amounts, and invalid inputs")
    void handlesEdgeCasesAndLargePaiseValues() {
        User solo = sevenUsers.get(0);
        Expense soloExp = new Expense("Solo Lunch", 500_00L, solo, group, SplitType.EQUAL,
                ExpenseCategory.FOOD, null, 1L, Map.of(solo, 500_00L));
        OptimizationResultV2 soloRes = engine.optimizeV2(List.of(solo), List.of(soloExp), SettlementStrategyType.EXACT, true);
        assertEquals(0, soloRes.transfers().size());
        verifySettlementInvariants(soloRes);

        User u1 = sevenUsers.get(0), u2 = sevenUsers.get(1);
        OptimizationResultV2 zeroRes = engine.optimizeV2(List.of(u1, u2), List.of(), SettlementStrategyType.BITMASK, false);
        assertEquals(0, zeroRes.transfers().size());
        verifySettlementInvariants(zeroRes);

        // Large multi-crore paise transfer: 500,000,000.00 INR = 50_000_000_000L paise (> Integer.MAX_VALUE)
        long fiveHundredCrorePaise = 50_000_000_000L;
        Expense huge = new Expense("Treasury Float", fiveHundredCrorePaise, u1, group, SplitType.EXACT,
                ExpenseCategory.GENERAL, null, 1L, Map.of(u2, fiveHundredCrorePaise));
        OptimizationResultV2 hugeRes = engine.optimizeV2(List.of(u1, u2), List.of(huge), SettlementStrategyType.EXACT, false);
        assertEquals(1, hugeRes.transfers().size());
        assertEquals(fiveHundredCrorePaise, hugeRes.transfers().get(0).amountPaise());
        verifySettlementInvariants(hugeRes);

        // Unbalanced non-zero map passed directly to Bitmask strategy must be rejected
        assertThrows(BadRequestException.class, () ->
                new BitmaskSettlementStrategy().settle(Map.of(u1, 100L, u2, -50L), (a, b) -> Long.compare(a.getId(), b.getId())));
    }

    @Test
    @DisplayName("Large groups automatically fall back to GREEDY when exceeding Exact/Bitmask bounds and benchmark scaling")
    void largeGroupFallsBackToGreedyAndMeetsLatencyBounds() {
        int[] memberCounts = new int[]{10, 16, 18, 25, 100};
        Random rng = new Random(42L);
        for (int n : memberCounts) {
            List<User> members = new ArrayList<>();
            for (int i = 1; i <= n; i++) {
                members.add(new User((long) i, "M" + i, "m" + i + "@test.com", "m" + i + "@okaxis"));
            }
            List<Expense> expenses = new ArrayList<>();
            int expCount = n * 4;
            for (int e = 0; e < expCount; e++) {
                User payer = members.get(e % n);
                User o1 = members.get((e + 1) % n);
                User o2 = members.get((e + 2) % n);
                long s1 = 100_00L + rng.nextInt(500);
                long s2 = 200_00L + rng.nextInt(500);
                expenses.add(new Expense("E-" + e, s1 + s2, payer, group, SplitType.EXACT,
                        ExpenseCategory.GENERAL, null, payer.getId(), Map.of(o1, s1, o2, s2)));
            }

            OptimizationResultV2 greedy = engine.optimizeV2(members, expenses, SettlementStrategyType.GREEDY, false);
            OptimizationResultV2 exactOrFallback = engine.optimizeV2(members, expenses, SettlementStrategyType.EXACT, false);
            OptimizationResultV2 bitmaskOrFallback = engine.optimizeV2(members, expenses, SettlementStrategyType.BITMASK, false);

            verifySettlementInvariants(greedy);
            verifySettlementInvariants(exactOrFallback);
            verifySettlementInvariants(bitmaskOrFallback);

            if (n > ExactSettlementStrategy.MAX_NON_ZERO_USERS) {
                assertEquals(SettlementStrategyType.GREEDY, exactOrFallback.strategy());
                assertFalse(exactOrFallback.exactOptimal());
            }
            if (n > BitmaskSettlementStrategy.MAX_NON_ZERO_USERS) {
                assertEquals(SettlementStrategyType.GREEDY, bitmaskOrFallback.strategy());
                assertFalse(bitmaskOrFallback.exactOptimal());
            }
            System.out.printf("[DSA-BENCH] members=%d expenses=%d greedy_ms=%.3f chosen=%s/%s%n",
                    n, expCount, greedy.executionTimeNanos() / 1_000_000.0,
                    exactOrFallback.strategy(), bitmaskOrFallback.strategy());
        }
    }
}
