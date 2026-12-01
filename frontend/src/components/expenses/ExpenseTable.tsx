import { Ban, Pencil } from "lucide-react";
import type { ExpenseV2 } from "../../types/api";
import { formatPaise, formatShortDate } from "../../utils/format";

export function ExpenseTable({
  expenses,
  canWrite,
  onEdit,
  onCancel,
}: {
  expenses: ExpenseV2[];
  canWrite: boolean;
  onEdit: (expense: ExpenseV2) => void;
  onCancel: (expenseId: number) => void;
}) {
  return (
    <div className="bg-card border border-line rounded-xl overflow-hidden">
      <div className="px-5 py-4 border-b border-line flex items-center justify-between">
        <h3 className="text-sm font-semibold text-ink">Expense History</h3>
        <span className="text-xs font-mono text-muted">{expenses.length} item(s)</span>
      </div>

      {expenses.length === 0 ? (
        <p className="p-6 text-sm text-muted text-center">No expenses recorded in this group.</p>
      ) : (
        <div className="divide-y divide-line">
          {expenses.map((exp) => {
            const cancelled = exp.status === "CANCELLED";
            return (
              <div
                key={exp.id}
                className={`px-5 py-4 flex flex-wrap items-center justify-between gap-3 ${
                  cancelled ? "opacity-55" : ""
                }`}
              >
                <div className="min-w-0 flex-1 space-y-1">
                  <div className="flex items-center gap-2 flex-wrap">
                    <p className={`text-sm font-semibold text-ink ${cancelled ? "line-through" : ""}`}>
                      {exp.description}
                    </p>
                    <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-surface border border-line text-indigo-400">
                      {exp.splitType}
                    </span>
                    <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-surface border border-line text-muted">
                      {exp.category}
                    </span>
                    {cancelled && (
                      <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-red-500/20 text-red-400">
                        CANCELLED
                      </span>
                    )}
                  </div>
                  <p className="text-xs text-muted">
                    Paid by <span className="text-ink font-medium">{exp.paidBy.name}</span> ·{" "}
                    {formatShortDate(exp.createdAt)} ·{" "}
                    {exp.splits.map((s) => `${s.user.name.split(" ")[0]} ${formatPaise(s.owedPaise)}`).join(", ")}
                  </p>
                </div>

                <div className="flex items-center gap-2.5 shrink-0">
                  <span className="text-sm font-bold font-mono tabular-nums text-ink">
                    {formatPaise(exp.amountPaise)}
                  </span>
                  {canWrite && !cancelled && (
                    <>
                      <button
                        type="button"
                        onClick={() => onEdit(exp)}
                        className="p-1.5 rounded-lg border border-line text-muted hover:text-indigo-400"
                        title="Edit expense"
                        aria-label={`Edit ${exp.description}`}
                      >
                        <Pencil className="w-3.5 h-3.5" />
                      </button>
                      <button
                        type="button"
                        onClick={() => onCancel(exp.id)}
                        className="p-1.5 rounded-lg border border-line text-muted hover:text-red-400"
                        title="Cancel expense"
                        aria-label={`Cancel ${exp.description}`}
                      >
                        <Ban className="w-3.5 h-3.5" />
                      </button>
                    </>
                  )}
                </div>
              </div>
            );
          })}
        </div>
      )}
    </div>
  );
}
