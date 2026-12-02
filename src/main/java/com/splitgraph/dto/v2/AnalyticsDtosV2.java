package com.splitgraph.dto.v2;

import com.splitgraph.model.ExpenseCategory;

import java.util.List;

public final class AnalyticsDtosV2 {

    private AnalyticsDtosV2() {
    }

    public record OverviewAnalyticsResponse(
            Long groupId,
            String groupName,
            long totalSpendPaise,
            double totalSpendRupees,
            long expenseCount,
            long averagePerMemberPaise,
            long averagePerExpensePaise,
            String topCategory,
            String highestSpenderName,
            long highestSpenderPaise,
            long totalSettlementCount,
            long confirmedSettlementCount,
            double settlementCompletionRatePercent,
            List<MemberContributionPoint> memberContributions,
            List<CategorySpendPoint> categoryBreakdown,
            List<MonthlySpendPoint> monthlyTrends,
            List<WeeklySpendPoint> weeklyTrends
    ) {
    }

    public record MonthlySpendPoint(
            String month,
            long totalPaise,
            double totalRupees,
            long expenseCount
    ) {
    }

    public record WeeklySpendPoint(
            String weekLabel,
            long totalPaise,
            double totalRupees,
            long expenseCount
    ) {
    }

    public record CategorySpendPoint(
            ExpenseCategory category,
            long totalPaise,
            double totalRupees,
            double sharePercent,
            long expenseCount
    ) {
    }

    public record MemberContributionPoint(
            Long userId,
            String name,
            long paidPaise,
            long sharePaise,
            long netBalancePaise
    ) {
    }
}
