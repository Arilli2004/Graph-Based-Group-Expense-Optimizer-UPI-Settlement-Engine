package com.splitgraph.config;

import com.splitgraph.dsa.DebtSimplifierEngine;
import com.splitgraph.dsa.engine.OptimizationResultV2;
import com.splitgraph.dsa.strategy.PaiseTransfer;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseCategory;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.GroupMember;
import com.splitgraph.model.GroupRole;
import com.splitgraph.model.PlatformRole;
import com.splitgraph.model.Settlement;
import com.splitgraph.model.SettlementPlan;
import com.splitgraph.model.SettlementStrategyType;
import com.splitgraph.model.SplitType;
import com.splitgraph.model.User;
import com.splitgraph.repository.ExpenseGroupRepository;
import com.splitgraph.repository.ExpenseRepository;
import com.splitgraph.repository.GroupMemberRepository;
import com.splitgraph.repository.SettlementPlanRepository;
import com.splitgraph.repository.SettlementRepository;
import com.splitgraph.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Seeds the realistic demo group ("Hostel Room 304") on startup with 4 roommates,
 * 5 overlapping expenses containing a circular debt cycle, V2 auth credentials,
 * RBAC memberships, and an initial settlement plan.
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final ExpenseGroupRepository groupRepository;
    private final GroupMemberRepository groupMemberRepository;
    private final ExpenseRepository expenseRepository;
    private final SettlementPlanRepository settlementPlanRepository;
    private final SettlementRepository settlementRepository;
    private final DebtSimplifierEngine simplifierEngine;
    private final PasswordEncoder passwordEncoder;

    public DataSeeder(UserRepository userRepository,
                      ExpenseGroupRepository groupRepository,
                      GroupMemberRepository groupMemberRepository,
                      ExpenseRepository expenseRepository,
                      SettlementPlanRepository settlementPlanRepository,
                      SettlementRepository settlementRepository,
                      DebtSimplifierEngine simplifierEngine,
                      PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.groupRepository = groupRepository;
        this.groupMemberRepository = groupMemberRepository;
        this.expenseRepository = expenseRepository;
        this.settlementPlanRepository = settlementPlanRepository;
        this.settlementRepository = settlementRepository;
        this.simplifierEngine = simplifierEngine;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (groupRepository.count() > 0) {
            return;
        }

        String demoHash = passwordEncoder.encode("SplitGraph@2026");

        User rahul = createDemoUser("Rahul Sharma", "rahul.sharma@college.edu", "rahul@okaxis", demoHash, PlatformRole.USER);
        User karthik = createDemoUser("Karthik Nair", "karthik.nair@college.edu", "karthik@okicici", demoHash, PlatformRole.USER);
        User ananya = createDemoUser("Ananya Iyer", "ananya.iyer@college.edu", "ananya@ybl", demoHash, PlatformRole.USER);
        User vikram = createDemoUser("Vikram Patel", "vikram.patel@college.edu", "vikram@oksbi", demoHash, PlatformRole.USER);
        createDemoUser("Platform Admin", "admin@splitgraph.app", "admin@okaxis", passwordEncoder.encode("Admin@2026"), PlatformRole.ADMIN);

        ExpenseGroup hostelGroup = groupRepository.save(
                new ExpenseGroup("Hostel Room 304", "Shared hostel room bills, food orders, and utilities", rahul.getId())
        );

        groupMemberRepository.save(new GroupMember(hostelGroup, rahul, GroupRole.OWNER));
        groupMemberRepository.save(new GroupMember(hostelGroup, karthik, GroupRole.ADMIN));
        groupMemberRepository.save(new GroupMember(hostelGroup, ananya, GroupRole.MEMBER));
        groupMemberRepository.save(new GroupMember(hostelGroup, vikram, GroupRole.MEMBER));

        Instant now = Instant.now();

        Expense e1 = saveExpense(hostelGroup, "Act Fibernet & Electricity Bill", 1200_00L, karthik, SplitType.EQUAL,
                ExpenseCategory.UTILITIES, paiseMap(rahul, 300_00L, karthik, 300_00L, ananya, 300_00L, vikram, 300_00L),
                now.minus(4, ChronoUnit.DAYS));

        Expense e2 = saveExpense(hostelGroup, "Late Night Biryani & Kebabs", 1000_00L, ananya, SplitType.EXACT,
                ExpenseCategory.FOOD, paiseMap(karthik, 600_00L, ananya, 200_00L, vikram, 200_00L),
                now.minus(3, ChronoUnit.DAYS));

        Expense e3 = saveExpense(hostelGroup, "DMart Groceries & Coffee", 1200_00L, rahul, SplitType.EXACT,
                ExpenseCategory.GROCERIES, paiseMap(ananya, 600_00L, rahul, 300_00L, vikram, 300_00L),
                now.minus(2, ChronoUnit.DAYS));

        Expense e4 = saveExpense(hostelGroup, "20L Water Cans & Cleaning Kit", 800_00L, vikram, SplitType.EQUAL,
                ExpenseCategory.GROCERIES, paiseMap(rahul, 200_00L, karthik, 200_00L, ananya, 200_00L, vikram, 200_00L),
                now.minus(1, ChronoUnit.DAYS));

        Expense e5 = saveExpense(hostelGroup, "Weekend IMAX Tickets & Snacks", 500_00L, karthik, SplitType.EXACT,
                ExpenseCategory.ENTERTAINMENT, paiseMap(rahul, 300_00L, karthik, 200_00L),
                now.minus(4, ChronoUnit.HOURS));

        List<User> members = List.of(rahul, karthik, ananya, vikram);
        List<Expense> expenses = List.of(e1, e2, e3, e4, e5);
        OptimizationResultV2 opt = simplifierEngine.optimizeV2(members, expenses, SettlementStrategyType.GREEDY, false);

        SettlementPlan plan = settlementPlanRepository.save(new SettlementPlan(
                hostelGroup,
                opt.strategy(),
                opt.exactOptimal(),
                opt.executionTimeNanos(),
                opt.iterations(),
                opt.rawDebtEdges().size(),
                opt.transfers().size(),
                opt.detectedCycles().size(),
                opt.totalVolumePaise(),
                "[]",
                "[]",
                rahul.getId()
        ));

        for (int i = 0; i < opt.transfers().size(); i++) {
            PaiseTransfer tx = opt.transfers().get(i);
            String ref = "SG-" + plan.getId() + "-" + (i + 1);
            String link = simplifierEngine.generateUpiDeepLink(tx.to(), tx.amountPaise(), ref);
            settlementRepository.save(new Settlement(plan, hostelGroup, tx.from(), tx.to(), tx.amountPaise(), link));
        }

        log.info("Seeded V2 demo group 'Hostel Room 304' with 4 roommates, 5 expenses, and {} initial settlements",
                opt.transfers().size());
    }

    private User createDemoUser(String name, String email, String upiId, String passwordHash, PlatformRole role) {
        User user = new User(name, email, upiId);
        user.setPasswordHash(passwordHash);
        user.setPlatformRole(role);
        return userRepository.save(user);
    }

    private Expense saveExpense(ExpenseGroup group, String description, long amountPaise, User paidBy,
                                SplitType splitType, ExpenseCategory category,
                                Map<User, Long> splits, Instant createdAt) {
        Expense expense = new Expense(description, amountPaise, paidBy, group, splitType, category, null, paidBy.getId(), splits);
        expense.setCreatedAt(createdAt);
        return expenseRepository.save(expense);
    }

    private Map<User, Long> paiseMap(Object... entries) {
        Map<User, Long> map = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            map.put((User) entries[i], (Long) entries[i + 1]);
        }
        return map;
    }
}
