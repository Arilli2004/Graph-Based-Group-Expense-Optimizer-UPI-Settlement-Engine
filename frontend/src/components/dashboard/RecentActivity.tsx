import type { ExpenseV2 } from "../../types/api";
import { formatPaise, formatShortDate } from "../../utils/format";

export function RecentActivity({ expenses }: { expenses: ExpenseV2[] }) {
  return (
    <div className="bg-card border border-line rounded-xl overflow-hidden">
      <div className="px-5 py-4 border-b border-line flex items-center justify-between">
        <h3 className="text-sm font-semibold text-ink">Recent Transactions</h3>
        <span className="text-xs font-mono text-muted">{expenses.length} shown</span>
      </div>
      {expenses.length === 0 ? (
        <p className="p-6 text-sm text-muted text-center">No expenses recorded in this group yet.</p>
      ) : (
        <ul className="divide-y divide-line">
          {expenses.slice(0, 6).map((exp) => (
            <li key={exp.id} className="px-5 py-3.5 flex items-center justify-between gap-3">
              <div className="min-w-0">
                <div className="flex items-center gap-2">
                  <p className="text-sm font-medium text-ink truncate">{exp.description}</p>
                  <span className="text-[10px] font-mono px-1.5 py-0.5 rounded bg-indigo-500/15 text-indigo-400">
                    {exp.category}
                  </span>
                </div>
                <p className="text-xs text-muted mt-0.5">
                  Paid by {exp.paidBy.name} · {formatShortDate(exp.createdAt)}
                </p>
              </div>
              <span className="text-sm font-bold font-mono tabular-nums text-ink shrink-0">
                {formatPaise(exp.amountPaise)}
              </span>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
