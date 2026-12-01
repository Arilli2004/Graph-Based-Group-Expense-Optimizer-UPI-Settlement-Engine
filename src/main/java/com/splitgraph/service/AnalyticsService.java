package com.splitgraph.service;

import com.lowagie.text.Document;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.pdf.PdfWriter;
import com.splitgraph.dsa.DebtSimplifierEngine;
import com.splitgraph.dto.v2.AnalyticsDtosV2.CategorySpendPoint;
import com.splitgraph.dto.v2.AnalyticsDtosV2.MemberContributionPoint;
import com.splitgraph.dto.v2.AnalyticsDtosV2.MonthlySpendPoint;
import com.splitgraph.dto.v2.AnalyticsDtosV2.OverviewAnalyticsResponse;
import com.splitgraph.dto.v2.AnalyticsDtosV2.WeeklySpendPoint;
import com.splitgraph.model.Expense;
import com.splitgraph.model.ExpenseCategory;
import com.splitgraph.model.ExpenseGroup;
import com.splitgraph.model.ExpenseStatus;
import com.splitgraph.model.PaymentStatus;
import com.splitgraph.model.Settlement;
import com.splitgraph.model.User;
import com.splitgraph.repository.ExpenseRepository;
import com.splitgraph.repository.SettlementRepository;
import com.splitgraph.util.MoneyUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.WeekFields;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

@Service
public class AnalyticsService {

    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM").withZone(ZoneOffset.UTC);

    private final GroupService groupService;
    private final ExpenseRepository expenseRepository;
    private final SettlementRepository settlementRepository;
    private final DebtSimplifierEngine engine;

    public AnalyticsService(GroupService groupService,
                            ExpenseRepository expenseRepository,
                            SettlementRepository settlementRepository,
                            DebtSimplifierEngine engine) {
        this.groupService = groupService;
        this.expenseRepository = expenseRepository;
        this.settlementRepository = settlementRepository;
        this.engine = engine;
    }

    @Transactional(readOnly = true)
    public OverviewAnalyticsResponse getGroupAnalytics(Long groupId, Instant fromDate, Instant toDate) {
        ExpenseGroup group = groupService.findGroupWithMembersOrThrow(groupId);
        List<Expense> expenses = filterExpenses(expenseRepository.findByGroupIdWithDetails(groupId), fromDate, toDate);
        List<Settlement> settlements = settlementRepository.findByGroupIdWithUsers(groupId);

        long totalSpendPaise = expenses.stream().mapToLong(Expense::getAmountPaise).sum();
        long expenseCount = expenses.size();
        int memberCount = Math.max(1, group.getMembers().size());
        long avgPerMember = totalSpendPaise / memberCount;
        long avgPerExpense = expenseCount > 0 ? totalSpendPaise / expenseCount : 0L;

        // Category breakdown
        Map<ExpenseCategory, Long> catPaise = new EnumMap<>(ExpenseCategory.class);
        Map<ExpenseCategory, Long> catCounts = new EnumMap<>(ExpenseCategory.class);
        for (Expense e : expenses) {
            ExpenseCategory cat = e.getCategory() != null ? e.getCategory() : ExpenseCategory.GENERAL;
            catPaise.merge(cat, e.getAmountPaise(), Long::sum);
            catCounts.merge(cat, 1L, Long::sum);
        }

        List<CategorySpendPoint> categoryBreakdown = catPaise.entrySet().stream()
                .sorted(Map.Entry.<ExpenseCategory, Long>comparingByValue().reversed())
                .map(e -> new CategorySpendPoint(
                        e.getKey(),
                        e.getValue(),
                        MoneyUtils.paiseToRupees(e.getValue()),
                        totalSpendPaise > 0 ? Math.round((e.getValue() * 10000.0) / totalSpendPaise) / 100.0 : 0.0,
                        catCounts.getOrDefault(e.getKey(), 0L)
                ))
                .toList();

        String topCategory = categoryBreakdown.isEmpty() ? "NONE" : categoryBreakdown.get(0).category().name();

        // Member contributions
        Map<Long, Long> paidByMember = new LinkedHashMap<>();
        Map<Long, Long> shareByMember = new LinkedHashMap<>();
        for (User m : group.getMembers()) {
            paidByMember.put(m.getId(), 0L);
            shareByMember.put(m.getId(), 0L);
        }
        for (Expense e : expenses) {
            paidByMember.merge(e.getPaidBy().getId(), e.getAmountPaise(), Long::sum);
            for (Map.Entry<User, Long> split : e.getPaiseSplits().entrySet()) {
                shareByMember.merge(split.getKey().getId(), split.getValue(), Long::sum);
            }
        }
        List<Settlement> confirmedList = settlements.stream()
                .filter(s -> s.getStatus() == PaymentStatus.CONFIRMED)
                .toList();
        Map<User, Long> netBalances = engine.computeNetBalancesPaise(
                group.getMembers(), expenses, confirmedList);

        List<MemberContributionPoint> memberContributions = group.getMembers().stream()
                .map(m -> new MemberContributionPoint(
                        m.getId(),
                        m.getName(),
                        paidByMember.getOrDefault(m.getId(), 0L),
                        shareByMember.getOrDefault(m.getId(), 0L),
                        netBalances.getOrDefault(m, 0L)
                ))
                .sorted(Comparator.comparingLong(MemberContributionPoint::paidPaise).reversed())
                .toList();

        String highestSpenderName = memberContributions.isEmpty() ? "N/A" : memberContributions.get(0).name();
        long highestSpenderPaise = memberContributions.isEmpty() ? 0L : memberContributions.get(0).paidPaise();

        // Monthly & Weekly trends
        Map<String, Long> monthlyPaise = new TreeMap<>();
        Map<String, Long> monthlyCount = new TreeMap<>();
        Map<String, Long> weeklyPaise = new TreeMap<>();
        Map<String, Long> weeklyCount = new TreeMap<>();

        WeekFields wf = WeekFields.ISO;
        for (Expense e : expenses) {
            String monthKey = MONTH_FMT.format(e.getCreatedAt());
            monthlyPaise.merge(monthKey, e.getAmountPaise(), Long::sum);
            monthlyCount.merge(monthKey, 1L, Long::sum);

            var zdt = e.getCreatedAt().atZone(ZoneOffset.UTC);
            String weekKey = String.format(Locale.US, "%d-W%02d",
                    zdt.get(wf.weekBasedYear()), zdt.get(wf.weekOfWeekBasedYear()));
            weeklyPaise.merge(weekKey, e.getAmountPaise(), Long::sum);
            weeklyCount.merge(weekKey, 1L, Long::sum);
        }

        List<MonthlySpendPoint> monthlyTrends = monthlyPaise.entrySet().stream()
                .map(e -> new MonthlySpendPoint(e.getKey(), e.getValue(), MoneyUtils.paiseToRupees(e.getValue()),
                        monthlyCount.getOrDefault(e.getKey(), 0L)))
                .toList();

        List<WeeklySpendPoint> weeklyTrends = weeklyPaise.entrySet().stream()
                .map(e -> new WeeklySpendPoint(e.getKey(), e.getValue(), MoneyUtils.paiseToRupees(e.getValue()),
                        weeklyCount.getOrDefault(e.getKey(), 0L)))
                .toList();

        List<Settlement> activeSettlements = settlements.stream()
                .filter(s -> s.getStatus() != PaymentStatus.FAILED)
                .toList();
        long totalSettlements = activeSettlements.size();
        long confirmedSettlements = activeSettlements.stream()
                .filter(s -> s.getStatus() == PaymentStatus.CONFIRMED)
                .count();
        double completionRate = totalSettlements > 0
                ? Math.round((confirmedSettlements * 10000.0) / totalSettlements) / 100.0
                : 100.0;

        return new OverviewAnalyticsResponse(
                group.getId(),
                group.getGroupName(),
                totalSpendPaise,
                MoneyUtils.paiseToRupees(totalSpendPaise),
                expenseCount,
                avgPerMember,
                avgPerExpense,
                topCategory,
                highestSpenderName,
                highestSpenderPaise,
                totalSettlements,
                confirmedSettlements,
                completionRate,
                memberContributions,
                categoryBreakdown,
                monthlyTrends,
                weeklyTrends
        );
    }

    @Transactional(readOnly = true)
    public byte[] exportExpensesCsv(Long groupId, Instant fromDate, Instant toDate) {
        ExpenseGroup group = groupService.findGroupWithMembersOrThrow(groupId);
        List<Expense> expenses = filterExpenses(expenseRepository.findByGroupIdWithDetails(groupId), fromDate, toDate);

        StringBuilder sb = new StringBuilder();
        sb.append("ExpenseId,Group,Description,Category,SplitType,AmountINR,AmountPaise,PaidBy,CreatedAt\n");
        for (Expense e : expenses) {
            sb.append(e.getId()).append(',')
                    .append(csvEscape(group.getGroupName())).append(',')
                    .append(csvEscape(e.getDescription())).append(',')
                    .append(e.getCategory().name()).append(',')
                    .append(e.getSplitType().name()).append(',')
                    .append(MoneyUtils.paiseToDecimalString(e.getAmountPaise())).append(',')
                    .append(e.getAmountPaise()).append(',')
                    .append(csvEscape(e.getPaidBy().getName())).append(',')
                    .append(e.getCreatedAt().toString()).append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    @Transactional(readOnly = true)
    public byte[] exportAnalyticsPdf(Long groupId, Instant fromDate, Instant toDate) {
        OverviewAnalyticsResponse overview = getGroupAnalytics(groupId, fromDate, toDate);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document();
            PdfWriter.getInstance(doc, out);
            doc.open();
            doc.add(new Paragraph("SplitGraph V2 — Financial Analytics Report",
                    FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16)));
            doc.add(new Paragraph("Group: " + overview.groupName()));
            doc.add(new Paragraph("Total Group Spend: INR " + MoneyUtils.paiseToDecimalString(overview.totalSpendPaise())));
            doc.add(new Paragraph("Expense Count: " + overview.expenseCount()));
            doc.add(new Paragraph("Top Category: " + overview.topCategory()));
            doc.add(new Paragraph("Highest Spender: " + overview.highestSpenderName()
                    + " (INR " + MoneyUtils.paiseToDecimalString(overview.highestSpenderPaise()) + ")"));
            doc.add(new Paragraph("Settlement Completion Rate: " + overview.settlementCompletionRatePercent() + "%"));
            doc.add(new Paragraph(" "));
            doc.add(new Paragraph("Member Contributions:", FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12)));
            for (MemberContributionPoint m : overview.memberContributions()) {
                doc.add(new Paragraph(String.format(" - %s | Paid: INR %s | Share: INR %s | Net: INR %s",
                        m.name(),
                        MoneyUtils.paiseToDecimalString(m.paidPaise()),
                        MoneyUtils.paiseToDecimalString(m.sharePaise()),
                        MoneyUtils.paiseToDecimalString(m.netBalancePaise()))));
            }
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate analytics PDF report", ex);
        }
    }

    private List<Expense> filterExpenses(List<Expense> expenses, Instant fromDate, Instant toDate) {
        return expenses.stream()
                .filter(e -> e.getStatus() == ExpenseStatus.ACTIVE)
                .filter(e -> fromDate == null || !e.getCreatedAt().isBefore(fromDate))
                .filter(e -> toDate == null || !e.getCreatedAt().isAfter(toDate))
                .toList();
    }

    private String csvEscape(String value) {
        if (value == null) {
            return "";
        }
        String escaped = value.replace("\"", "\"\"");
        return "\"" + escaped + "\"";
    }
}
