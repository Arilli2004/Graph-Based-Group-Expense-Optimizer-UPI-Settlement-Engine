package com.splitgraph.config;

import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.SplitType;
import com.splitgraph.model.User;
import com.splitgraph.repository.ExpenseGroupRepository;
import com.splitgraph.repository.ExpenseRepository;
import com.splitgraph.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Seeds a realistic demo group ("Hostel Room 304") on startup with 4 roommates
 * and 5 overlapping expenses containing a circular debt cycle (Rahul -> Karthik -> Ananya -> Rahul)
 * so the dashboard and graph visualizer work immediately out of the box.
 */
@Component
public class DataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final UserRepository userRepository;
    private final ExpenseGroupRepository groupRepository;
    private final ExpenseRepository expenseRepository;

    public DataSeeder(UserRepository userRepository,
                      ExpenseGroupRepository groupRepository,
                      ExpenseRepository expenseRepository) {
        this.userRepository = userRepository;
        this.groupRepository = groupRepository;
        this.expenseRepository = expenseRepository;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (groupRepository.count() > 0) {
            return;
        }

        User rahul = userRepository.save(new User("Rahul Sharma", "rahul.sharma@college.edu", "rahul@okaxis"));
        User karthik = userRepository.save(new User("Karthik Nair", "karthik.nair@college.edu", "karthik@okicici"));
        User ananya = userRepository.save(new User("Ananya Iyer", "ananya.iyer@college.edu", "ananya@ybl"));
        User vikram = userRepository.save(new User("Vikram Patel", "vikram.patel@college.edu", "vikram@oksbi"));

        ExpenseGroup hostelGroup = new ExpenseGroup("Hostel Room 304");
        hostelGroup.addMember(rahul);
        hostelGroup.addMember(karthik);
        hostelGroup.addMember(ananya);
        hostelGroup.addMember(vikram);
        hostelGroup = groupRepository.save(hostelGroup);

        Instant now = Instant.now();

        // 1. Wi-Fi & Electricity Bill: Karthik paid 1200 split equally (300 each)
        saveExpense(hostelGroup, "Act Fibernet & Electricity Bill", 1200.00, karthik, SplitType.EQUAL,
                mapOf(rahul, 300.00, karthik, 300.00, ananya, 300.00, vikram, 300.00),
                now.minus(4, ChronoUnit.DAYS));

        // 2. Late Night Biryani Order: Ananya paid 1000 (Karthik 600, Ananya 200, Vikram 200) -> Karthik owes Ananya net 300
        saveExpense(hostelGroup, "Late Night Biryani & Kebabs", 1000.00, ananya, SplitType.EXACT,
                mapOf(karthik, 600.00, ananya, 200.00, vikram, 200.00),
                now.minus(3, ChronoUnit.DAYS));

        // 3. DMart Monthly Groceries: Rahul paid 1200 (Ananya 600, Rahul 300, Vikram 300) -> completes Rahul->Karthik->Ananya->Rahul cycle
        saveExpense(hostelGroup, "DMart Groceries & Coffee", 1200.00, rahul, SplitType.EXACT,
                mapOf(ananya, 600.00, rahul, 300.00, vikram, 300.00),
                now.minus(2, ChronoUnit.DAYS));

        // 4. Water Cans & Cleaning Supplies: Vikram paid 800 split equally (200 each)
        saveExpense(hostelGroup, "20L Water Cans & Cleaning Kit", 800.00, vikram, SplitType.EQUAL,
                mapOf(rahul, 200.00, karthik, 200.00, ananya, 200.00, vikram, 200.00),
                now.minus(1, ChronoUnit.DAYS));

        // 5. Weekend Movie & Popcorn: Karthik paid 500 (Rahul 300, Karthik 200)
        saveExpense(hostelGroup, "Weekend IMAX Tickets & Snacks", 500.00, karthik, SplitType.EXACT,
                mapOf(rahul, 300.00, karthik, 200.00),
                now.minus(4, ChronoUnit.HOURS));

        log.info("Seeded demo group 'Hostel Room 304' with 4 roommates and 5 expenses");
    }

    private void saveExpense(ExpenseGroup group, String description, double amount, User paidBy,
                             SplitType splitType, Map<User, Double> splits, Instant createdAt) {
        Expense expense = new Expense(description, amount, paidBy, group, splitType, splits);
        expense.setCreatedAt(createdAt);
        expenseRepository.save(expense);
    }

    private Map<User, Double> mapOf(Object... entries) {
        Map<User, Double> map = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            map.put((User) entries[i], (Double) entries[i + 1]);
        }
        return map;
    }
}
