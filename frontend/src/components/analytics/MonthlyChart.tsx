import { ResponsiveContainer, AreaChart, Area, XAxis, YAxis, Tooltip, CartesianGrid } from "recharts";
import type { OverviewAnalytics } from "../../types/api";
import { formatPaise } from "../../utils/format";

export function MonthlyChart({ data }: { data: OverviewAnalytics["monthlyTrends"] }) {
  return (
    <div className="bg-card border border-line rounded-xl p-5">
      <h3 className="text-sm font-semibold text-ink mb-4">Monthly Spend Trend</h3>
      <div className="h-64">
        <ResponsiveContainer width="100%" height="100%">
          <AreaChart data={data}>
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
              formatter={(value: number) => [formatPaise(Math.round(value * 100)), "Total"]}
            />
            <Area
              type="monotone"
              dataKey="totalRupees"
              stroke="#8b5cf6"
              fill="#6366f1"
              fillOpacity={0.25}
              animationDuration={300}
            />
          </AreaChart>
        </ResponsiveContainer>
      </div>
    </div>
  );
}
