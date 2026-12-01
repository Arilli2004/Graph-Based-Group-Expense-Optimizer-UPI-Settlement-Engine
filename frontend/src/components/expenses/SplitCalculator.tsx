import type { GroupMemberDto, SplitType } from "../../types/api";
import { formatPaise } from "../../utils/format";

interface SplitCalculatorProps {
  members: GroupMemberDto[];
  splitType: SplitType;
  amountPaise: number;
  selectedParticipantIds: number[];
  onToggleParticipant: (userId: number) => void;
  exactSplitsPaise: Record<number, number>;
  onChangeExact: (userId: number, paise: number) => void;
  onDistributeEqually: () => void;
}

export function SplitCalculator({
  members,
  splitType,
  amountPaise,
  selectedParticipantIds,
  onToggleParticipant,
  exactSplitsPaise,
  onChangeExact,
  onDistributeEqually,
}: SplitCalculatorProps) {
  if (splitType === "EQUAL") {
    const count = selectedParticipantIds.length || 1;
    const perHeadPaise = Math.floor(amountPaise / count);
    return (
      <div className="space-y-2">
        <div className="flex items-center justify-between text-xs text-muted">
          <span>Select participants ({selectedParticipantIds.length} selected)</span>
          <span className="font-mono text-ink">~{formatPaise(perHeadPaise)} / person</span>
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-2 max-h-40 overflow-y-auto">
          {members.map((m) => {
            const checked = selectedParticipantIds.includes(m.userId);
            return (
              <label
                key={m.userId}
                className="flex items-center gap-2 px-3 py-2 rounded-lg bg-surface border border-line text-xs cursor-pointer"
              >
                <input
                  type="checkbox"
                  checked={checked}
                  onChange={() => onToggleParticipant(m.userId)}
                  className="rounded border-line text-indigo-600 focus:ring-indigo-500"
                />
                <span className="truncate text-ink font-medium">{m.name}</span>
              </label>
            );
          })}
        </div>
      </div>
    );
  }

  const allocated = Object.values(exactSplitsPaise).reduce((acc, v) => acc + (v || 0), 0);
  const matches = amountPaise > 0 && allocated === amountPaise;

  return (
    <div className="space-y-2">
      <div className="flex items-center justify-between text-xs">
        <span className="text-muted">Exact Amount per Member (₹)</span>
        <button
          type="button"
          onClick={onDistributeEqually}
          className="text-indigo-400 hover:underline font-medium"
        >
          Auto-split equally
        </button>
      </div>
      <div className="space-y-2 max-h-48 overflow-y-auto">
        {members.map((m) => {
          const valRupees = ((exactSplitsPaise[m.userId] ?? 0) / 100).toFixed(2);
          return (
            <div key={m.userId} className="flex items-center justify-between gap-2">
              <span className="text-xs font-medium text-ink truncate">{m.name}</span>
              <input
                type="number"
                step="0.01"
                min="0"
                aria-label={`Exact share for ${m.name}`}
                defaultValue={valRupees === "0.00" ? "" : valRupees}
                onChange={(e) => {
                  const rupees = parseFloat(e.target.value || "0");
                  onChangeExact(m.userId, Number.isFinite(rupees) ? Math.round(rupees * 100) : 0);
                }}
                placeholder="0.00"
                className="w-28 rounded-lg bg-surface border border-line px-2.5 py-1 text-xs font-mono text-right text-ink"
              />
            </div>
          );
        })}
      </div>
      <div className="flex items-center justify-between px-3 py-2 rounded-lg bg-surface border border-line text-xs font-mono">
        <span className="text-muted">Allocated:</span>
        <span className={matches ? "text-emerald-400 font-semibold" : "text-red-400 font-semibold"}>
          {formatPaise(allocated)} / {formatPaise(amountPaise)}
        </span>
      </div>
    </div>
  );
}
