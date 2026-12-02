import { lazy, Suspense } from "react";
import { useOutletContext, Link, useNavigate } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { ArrowDownLeft, ArrowUpRight, Clock, Wallet } from "lucide-react";
import type { AppOutletContext } from "../components/layout/AppShell";
import { analyticsApi, expensesApi, optimizationApi, settlementsApi } from "../api/endpoints";
import { useAuth } from "../context/AuthContext";
import { formatPaise } from "../utils/format";
import { BalanceCard } from "../components/dashboard/BalanceCard";
import { RecentActivity } from "../components/dashboard/RecentActivity";
import { EmptyState, LoadingCards, SpinnerBanner } from "../components/common/StateViews";

const ExpenseChart = lazy(() =>
  import("../components/dashboard/ExpenseChart").then((m) => ({ default: m.ExpenseChart }))
);
const CategoryChart = lazy(() =>
  import("../components/analytics/CategoryChart").then((m) => ({ default: m.CategoryChart }))
);

export function DashboardPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { groups, activeGroupId } = useOutletContext<AppOutletContext>();

  const { data: analytics, isLoading: loadingAnalytics } = useQuery({
    queryKey: ["analytics", activeGroupId],
    queryFn: () => analyticsApi.overview(activeGroupId!),
    enabled: Boolean(activeGroupId),
  });

  const { data: graphData } = useQuery({
    queryKey: ["optimization", activeGroupId, "GREEDY"],
    queryFn: () => optimizationApi.getGraph(activeGroupId!, "GREEDY"),
    enabled: Boolean(activeGroupId),
  });

  const { data: expensePage } = useQuery({
    queryKey: ["expenses", activeGroupId],
    queryFn: () => expensesApi.list(activeGroupId!, 0, 10),
    enabled: Boolean(activeGroupId),
  });

  const { data: settlements = [] } = useQuery({
    queryKey: ["settlements", activeGroupId],
    queryFn: () => settlementsApi.list(activeGroupId!),
    enabled: Boolean(activeGroupId),
  });

  if (groups.length === 0) {
    return (
      <EmptyState
        title="No Expense Groups Yet"
        description="Create your first roommate, hostel, or travel group to start tracking expenses and optimizing UPI settlements."
        actionLabel="Create a Group"
        onAction={() => navigate("/app/groups")}
      />
    );
  }

  const myBalance = graphData?.netBalances.find((b) => b.user.id === user?.id)?.netBalancePaise ?? 0;
  const youOwe = myBalance < 0 ? Math.abs(myBalance) : 0;
  const youAreOwed = myBalance > 0 ? myBalance : 0;
  const pendingSettlements = settlements.filter(
    (s) => s.status !== "CONFIRMED" && s.status !== "FAILED"
  ).length;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-ink">Financial Overview</h1>
          <p className="text-xs text-muted">Live integer-paise balances, trends, and active settlement status</p>
        </div>
        <div className="flex items-center gap-2">
          <Link
            to="/app/graph"
            className="px-3.5 py-2 rounded-lg text-xs font-semibold border border-line bg-card text-ink hover:border-indigo-500/50"
          >
            Inspect Graph
          </Link>
          <Link
            to="/app/groups"
            className="px-3.5 py-2 rounded-lg text-xs font-semibold bg-indigo-600 text-white hover:bg-indigo-500"
          >
            + Add Expense
          </Link>
        </div>
      </div>

      {loadingAnalytics ? (
        <LoadingCards count={4} />
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          <BalanceCard
            label="Total Group Expenditure"
            value={formatPaise(analytics?.totalSpendPaise ?? 0)}
            subtitle={`${analytics?.expenseCount ?? 0} active expenses`}
            icon={Wallet}
            tone="indigo"
          />
          <BalanceCard
            label="My Net Balance"
            value={`${myBalance > 0 ? "+" : ""}${formatPaise(myBalance)}`}
            subtitle={myBalance >= 0 ? "Overall net creditor" : "Overall net debtor"}
            icon={ArrowUpRight}
            tone={myBalance > 0 ? "success" : myBalance < 0 ? "danger" : "neutral"}
          />
          <BalanceCard
            label="You Owe / Are Owed"
            value={youOwe > 0 ? formatPaise(youOwe) : formatPaise(youAreOwed)}
            subtitle={youOwe > 0 ? "Total payable across group" : "Receivable from group"}
            icon={ArrowDownLeft}
            tone={youOwe > 0 ? "danger" : "success"}
          />
          <BalanceCard
            label="Pending Settlements"
            value={String(pendingSettlements)}
            subtitle={`${analytics?.settlementCompletionRatePercent ?? 100}% completion rate`}
            icon={Clock}
            tone="warning"
          />
        </div>
      )}

      {analytics && (
        <Suspense fallback={<SpinnerBanner label="Loading spending charts..." />}>
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <ExpenseChart analytics={analytics} />
            <CategoryChart data={analytics.categoryBreakdown} />
          </div>
        </Suspense>
      )}

      <RecentActivity expenses={expensePage?.content ?? []} />
    </div>
  );
}
