import { memo } from "react";
import type { LucideIcon } from "lucide-react";

interface BalanceCardProps {
  label: string;
  value: string;
  subtitle: string;
  icon: LucideIcon;
  tone?: "neutral" | "success" | "danger" | "indigo" | "warning";
}

export const BalanceCard = memo(function BalanceCard({
  label,
  value,
  subtitle,
  icon: Icon,
  tone = "neutral",
}: BalanceCardProps) {
  const toneStyles: Record<string, string> = {
    neutral: "text-ink",
    success: "text-emerald-400",
    danger: "text-red-400",
    indigo: "text-indigo-400",
    warning: "text-amber-400",
  };

  return (
    <div className="bg-card border border-line rounded-xl p-5 flex items-start justify-between gap-3">
      <div>
        <p className="text-xs font-medium text-muted uppercase tracking-wider">{label}</p>
        <p className={`mt-1.5 text-2xl font-bold font-mono tabular-nums ${toneStyles[tone]}`}>{value}</p>
        <p className="mt-1 text-xs text-muted">{subtitle}</p>
      </div>
      <div className="p-2.5 rounded-xl bg-surface border border-line text-indigo-400" aria-hidden="true">
        <Icon className="w-5 h-5" />
      </div>
    </div>
  );
});
