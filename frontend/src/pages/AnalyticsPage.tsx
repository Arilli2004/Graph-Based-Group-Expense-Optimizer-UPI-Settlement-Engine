import { lazy, Suspense, useState } from "react";
import { useOutletContext } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { Download } from "lucide-react";
import type { AppOutletContext } from "../components/layout/AppShell";
import { analyticsApi } from "../api/endpoints";
import { downloadAuthorizedBlob } from "../api/client";
import { formatPaise } from "../utils/format";
import { EmptyState, SpinnerBanner } from "../components/common/StateViews";

const MonthlyChart = lazy(() =>
  import("../components/analytics/MonthlyChart").then((m) => ({ default: m.MonthlyChart }))
);
const CategoryChart = lazy(() =>
  import("../components/analytics/CategoryChart").then((m) => ({ default: m.CategoryChart }))
);

export function AnalyticsPage() {
  const { activeGroupId } = useOutletContext<AppOutletContext>();
  const [fromDate, setFromDate] = useState("");
  const [toDate, setToDate] = useState("");

  const { data: analytics, isLoading } = useQuery({
    queryKey: ["analytics", activeGroupId, fromDate, toDate],
    queryFn: () => analyticsApi.overview(activeGroupId!, fromDate || undefined, toDate || undefined),
    enabled: Boolean(activeGroupId),
  });

  if (!activeGroupId) {
    return <EmptyState title="Select a Group" description="Pick a group to view spending analytics." />;
  }
  if (isLoading || !analytics) return <SpinnerBanner label="Computing group analytics..." />;

  const buildFilterQs = () => {
    const p = new URLSearchParams();
    if (fromDate) p.set("from", new Date(fromDate).toISOString());
    if (toDate) p.set("to", new Date(toDate + "T23:59:59Z").toISOString());
    const s = p.toString();
    return s ? `?${s}` : "";
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold text-ink">Financial Analytics &amp; Reports</h1>
          <p className="text-xs text-muted">
            Top category: <span className="font-mono text-indigo-400">{analytics.topCategory}</span> · Highest spender:{" "}
            <span className="text-ink font-medium">{analytics.highestSpenderName}</span>
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <input
            type="date"
            aria-label="From date"
            value={fromDate}
            onChange={(e) => setFromDate(e.target.value)}
            className="rounded-lg bg-card border border-line px-2.5 py-1.5 text-xs text-ink"
          />
          <input
            type="date"
            aria-label="To date"
            value={toDate}
            onChange={(e) => setToDate(e.target.value)}
            className="rounded-lg bg-card border border-line px-2.5 py-1.5 text-xs text-ink"
          />
          <button
            type="button"
            onClick={() =>
              void downloadAuthorizedBlob(
                `/api/v2/analytics/groups/${activeGroupId}/export/csv${buildFilterQs()}`,
                `splitgraph-group-${activeGroupId}.csv`
              )
            }
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold border border-line bg-card text-ink hover:border-indigo-500/50"
          >
            <Download className="w-3.5 h-3.5" /> CSV
          </button>
          <button
            type="button"
            onClick={() =>
              void downloadAuthorizedBlob(
                `/api/v2/analytics/groups/${activeGroupId}/export/pdf${buildFilterQs()}`,
                `splitgraph-report-${activeGroupId}.pdf`
              )
            }
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg text-xs font-semibold bg-indigo-600 text-white hover:bg-indigo-500"
          >
            <Download className="w-3.5 h-3.5" /> PDF Report
          </button>
        </div>
      </div>

      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="bg-card border border-line rounded-xl p-4">
          <p className="text-xs text-muted">Total Spend</p>
          <p className="text-xl font-bold font-mono text-ink mt-1">{formatPaise(analytics.totalSpendPaise)}</p>
        </div>
        <div className="bg-card border border-line rounded-xl p-4">
          <p className="text-xs text-muted">Avg / Member</p>
          <p className="text-xl font-bold font-mono text-ink mt-1">{formatPaise(analytics.averagePerMemberPaise)}</p>
        </div>
        <div className="bg-card border border-line rounded-xl p-4">
          <p className="text-xs text-muted">Avg / Expense</p>
          <p className="text-xl font-bold font-mono text-ink mt-1">{formatPaise(analytics.averagePerExpensePaise)}</p>
        </div>
        <div className="bg-card border border-line rounded-xl p-4">
          <p className="text-xs text-muted">Settlement Completion</p>
          <p className="text-xl font-bold font-mono text-emerald-400 mt-1">
            {analytics.settlementCompletionRatePercent}%
          </p>
        </div>
      </div>

      <Suspense fallback={<SpinnerBanner label="Rendering analytics charts..." />}>
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <MonthlyChart data={analytics.monthlyTrends} />
          <CategoryChart data={analytics.categoryBreakdown} />
        </div>
      </Suspense>

      <div className="bg-card border border-line rounded-xl overflow-hidden">
        <div className="px-5 py-4 border-b border-line">
          <h3 className="text-sm font-semibold text-ink">Member Contribution Breakdown</h3>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="bg-surface text-muted uppercase font-mono">
              <tr>
                <th className="px-4 py-3">Member</th>
                <th className="px-4 py-3">Total Paid</th>
                <th className="px-4 py-3">Consumption Share</th>
                <th className="px-4 py-3">Net Balance</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line">
              {analytics.memberContributions.map((m) => (
                <tr key={m.userId}>
                  <td className="px-4 py-3 font-medium text-ink">{m.name}</td>
                  <td className="px-4 py-3 font-mono">{formatPaise(m.paidPaise)}</td>
                  <td className="px-4 py-3 font-mono">{formatPaise(m.sharePaise)}</td>
                  <td
                    className={`px-4 py-3 font-mono font-semibold ${
                      m.netBalancePaise >= 0 ? "text-emerald-400" : "text-red-400"
                    }`}
                  >
                    {m.netBalancePaise > 0 ? "+" : ""}
                    {formatPaise(m.netBalancePaise)}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
