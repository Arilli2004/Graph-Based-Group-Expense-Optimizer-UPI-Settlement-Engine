import { ResponsiveContainer, BarChart, Bar, XAxis, YAxis, Tooltip, CartesianGrid } from "recharts";
import type { OverviewAnalytics } from "../../types/api";
import { formatPaise } from "../../utils/format";

export function ExpenseChart({ analytics }: { analytics: OverviewAnalytics }) {
  if (analytics.monthlyTrends.length === 0) {
    return (
      <div className="bg-card border border-line rounded-xl p-6 text-center text-sm text-muted">
        No monthly spending data yet.
      </div>
    );
  }

  return (
    <div className="bg-card border border-line rounded-xl p-5">
      <div className="flex items-center justify-between mb-4">
        <div>
          <h3 className="text-sm font-semibold text-ink">Monthly Group Expenditure</h3>
          <p className="text-xs text-muted">Aggregated from active integer-paise expenses</p>
        </div>
      </div>
      <div className="h-64 w-full">
        <ResponsiveContainer width="100%" height="100%">
          <BarChart data={analytics.monthlyTrends}>
            <CartesianGrid strokeDasharray="3 3" stroke="rgba(148,163,184,0.15)" />
            <XAxis dataKey="month" stroke="#94a3b8" fontSize={12} />
            <YAxis stroke="#94a3b8" fontSize={12} tickFormatter={(v) => `₹${v}`} />
            <Tooltip
              contentStyle={{
                backgroundColor: "#172033",
                borderColor: "#23304a",
                borderRadius: "0.75rem",
                color: "#f8fafc",
              }}
              formatter={(value: number) => [formatPaise(Math.round(value * 100)), "Spend"]}
            />
            <Bar dataKey="totalRupees" fill="#6366f1" radius={[6, 6, 0, 0]} animationDuration={300} />
          </BarChart>
        </ResponsiveContainer>
      </div>
    </div>
  );
}
