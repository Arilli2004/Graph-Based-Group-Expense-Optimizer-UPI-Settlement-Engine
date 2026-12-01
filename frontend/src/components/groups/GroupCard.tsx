import { Users, ArrowRight } from "lucide-react";
import type { GroupDetail } from "../../types/api";
import { formatPaise } from "../../utils/format";

export function GroupCard({
  group,
  isSelected,
  onSelect,
}: {
  group: GroupDetail;
  isSelected: boolean;
  onSelect: () => void;
}) {
  return (
    <button
      type="button"
      onClick={onSelect}
      className={`w-full text-left bg-card border rounded-xl p-5 transition-colors flex flex-col justify-between gap-4 ${
        isSelected ? "border-indigo-500 ring-1 ring-indigo-500/50" : "border-line hover:border-indigo-500/40"
      }`}
    >
      <div className="flex items-start justify-between gap-3">
        <div>
          <h3 className="text-base font-semibold text-ink">{group.groupName}</h3>
          <p className="text-xs text-muted mt-0.5 line-clamp-2">
            {group.description || "Shared expense group"}
          </p>
        </div>
        <span className="text-[11px] font-mono px-2 py-0.5 rounded bg-surface border border-line text-indigo-400">
          {group.currentUserRole}
        </span>
      </div>

      <div className="flex items-center justify-between pt-3 border-t border-line text-xs">
        <span className="inline-flex items-center gap-1.5 text-muted">
          <Users className="w-3.5 h-3.5" />
          {group.members.length} members · {group.expenseCount} bills
        </span>
        <span className="inline-flex items-center gap-1 font-mono font-semibold text-ink">
          {formatPaise(group.totalSpendPaise)}
          <ArrowRight className="w-3.5 h-3.5 text-indigo-400" />
        </span>
      </div>
    </button>
  );
}
