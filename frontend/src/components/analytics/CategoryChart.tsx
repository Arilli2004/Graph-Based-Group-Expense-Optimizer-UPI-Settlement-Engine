import { ResponsiveContainer, PieChart, Pie, Cell, Tooltip } from "recharts";
import type { OverviewAnalytics } from "../../types/api";
import { formatPaise } from "../../utils/format";

const COLORS = ["#6366f1", "#10b981", "#f59e0b", "#8b5cf6", "#ec4899", "#06b6d4"];

export function CategoryChart({ data }: { data: OverviewAnalytics["categoryBreakdown"] }) {
  return (
    <section
      className="bg-card border border-line rounded-xl p-5"
      role="region"
      aria-label={`Category Distribution chart across ${data.length} expense categories`}
    >
      <h3 className="text-sm font-semibold text-ink mb-4">Category Distribution</h3>
      {data.length === 0 ? (
        <p className="text-sm text-muted text-center py-12">No categorized expenses yet.</p>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 items-center">
          <div className="h-56">
            <ResponsiveContainer width="100%" height="100%">
              <PieChart>
                <Pie
                  data={data}
                  dataKey="totalRupees"
                  nameKey="category"
                  innerRadius={48}
                  outerRadius={80}
                  animationDuration={300}
                >
                  {data.map((_, idx) => (
                    <Cell key={idx} fill={COLORS[idx % COLORS.length]} />
                  ))}
                </Pie>
                <Tooltip
                  contentStyle={{
                    backgroundColor: "#172033",
                    borderColor: "#23304a",
                    borderRadius: "0.75rem",
                    color: "#f8fafc",
                  }}
                  formatter={(value: number) => formatPaise(Math.round(value * 100))}
                />
              </PieChart>
            </ResponsiveContainer>
          </div>
          <ul className="space-y-2 text-xs min-w-0">
            {data.map((item, idx) => (
              <li key={item.category} className="flex items-center justify-between gap-2 min-w-0">
                <span className="flex items-center gap-2 text-ink min-w-0 truncate">
                  <span
                    className="w-2.5 h-2.5 rounded-full shrink-0"
                    style={{ backgroundColor: COLORS[idx % COLORS.length] }}
                  />
                  <span className="truncate">{item.category}</span>
                </span>
                <span className="font-mono text-muted whitespace-nowrap shrink-0">
                  {formatPaise(item.totalPaise)} ({item.sharePercent}%)
                </span>
              </li>
            ))}
          </ul>
        </div>
      )}
    </section>
  );
}
