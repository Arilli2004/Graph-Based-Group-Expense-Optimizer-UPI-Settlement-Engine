import { GitBranch } from "lucide-react";
import type { DebtCycleDto } from "../../types/api";
import { formatPaise } from "../../utils/format";

export function CycleHighlight({ cycles }: { cycles: DebtCycleDto[] }) {
  if (cycles.length === 0) {
    return (
      <div className="bg-emerald-500/10 border border-emerald-500/30 rounded-xl px-4 py-3 text-xs text-emerald-300">
        No circular debt loops detected in the current pairwise debt graph.
      </div>
    );
  }

  return (
    <div className="bg-red-500/10 border border-red-500/30 rounded-xl p-4 space-y-2">
      <div className="flex items-center gap-2 text-xs font-semibold text-red-300">
        <GitBranch className="w-4 h-4" />
        <span>DFS Circular Debt Cycles Detected ({cycles.length})</span>
      </div>
      <ul className="space-y-1 text-xs">
        {cycles.map((c, idx) => (
          <li key={idx} className="font-mono text-red-200 flex flex-wrap items-center justify-between gap-2">
            <span>{c.cyclePath}</span>
            <span className="text-red-300 font-semibold">
              Bottleneck cancelled: {formatPaise(Math.round(c.bottleneckAmount * 100))}
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}
