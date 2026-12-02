import type { SettlementStrategyType } from "../../types/api";

const STRATEGIES: Array<{ id: SettlementStrategyType; label: string; badge: string }> = [
  { id: "GREEDY", label: "Greedy Dual Max-Heap", badge: "O(N log N)" },
  { id: "EXACT", label: "Exact Backtracking", badge: "N <= 18" },
  { id: "BITMASK", label: "Bitmask DP Partition", badge: "N <= 16" },
];

export function AlgorithmSelector({
  value,
  onChange,
}: {
  value: SettlementStrategyType;
  onChange: (strategy: SettlementStrategyType) => void;
}) {
  return (
    <div className="inline-flex flex-wrap gap-2" role="radiogroup" aria-label="Settlement Algorithm">
      {STRATEGIES.map((s) => {
        const active = value === s.id;
        return (
          <button
            key={s.id}
            type="button"
            onClick={() => onChange(s.id)}
            className={`px-3 py-2 rounded-lg border text-xs font-semibold transition-colors flex items-center gap-2 ${
              active
                ? "bg-indigo-600 border-indigo-500 text-white"
                : "bg-card border-line text-muted hover:text-ink"
            }`}
          >
            <span>{s.label}</span>
            <span className="font-mono text-[10px] opacity-80">{s.badge}</span>
          </button>
        );
      })}
    </div>
  );
}
