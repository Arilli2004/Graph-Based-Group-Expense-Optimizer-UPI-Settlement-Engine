import { useState } from "react";
import { useOutletContext } from "react-router-dom";
import { useMutation, useQuery } from "@tanstack/react-query";
import { FlaskConical } from "lucide-react";
import type { AppOutletContext } from "../components/layout/AppShell";
import { expensesApi, optimizationApi } from "../api/endpoints";
import { useToast } from "../context/ToastContext";
import type { SettlementStrategyType, SimulationResponse } from "../types/api";
import { formatPaise, rupeesToPaise } from "../utils/format";
import { AlgorithmSelector } from "../components/graph/AlgorithmSelector";
import { EmptyState } from "../components/common/StateViews";

export function SimulatorPage() {
  const { groups, activeGroupId } = useOutletContext<AppOutletContext>();
  const { pushToast } = useToast();
  const activeGroup = groups.find((g) => g.id === activeGroupId) ?? null;

  const [strategy, setStrategy] = useState<SettlementStrategyType>("GREEDY");
  const [tempDesc, setTempDesc] = useState("Hypothetical Cab");
  const [tempAmount, setTempAmount] = useState("600");
  const [tempPayerId, setTempPayerId] = useState<number>(activeGroup?.members[0]?.userId ?? 0);
  const [removedExpenseIds, setRemovedExpenseIds] = useState<number[]>([]);
  const [simResult, setSimResult] = useState<SimulationResponse | null>(null);

  const { data: expensePage } = useQuery({
    queryKey: ["expenses", activeGroupId],
    queryFn: () => expensesApi.list(activeGroupId!, 0, 25),
    enabled: Boolean(activeGroupId),
  });

  const simulateMutation = useMutation({
    mutationFn: () => {
      const amountPaise = rupeesToPaise(parseFloat(tempAmount || "0") || 0);
      return optimizationApi.simulate(activeGroupId!, {
        strategy,
        removedExpenseIds,
        addedExpenses:
          amountPaise > 0 && (tempPayerId || activeGroup?.members[0]?.userId)
            ? [
                {
                  description: tempDesc.trim() || "Simulated Expense",
                  amountPaise,
                  paidByUserId: tempPayerId || activeGroup!.members[0].userId,
                  splitType: "EQUAL",
                },
              ]
            : [],
      });
    },
    onSuccess: (res) => {
      setSimResult(res);
      pushToast("Simulation completed without modifying persisted data.");
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  if (!activeGroup) {
    return <EmptyState title="Select a Group" description="Select a group to run What-If settlement simulations." />;
  }

  const toggleExpenseRemoval = (id: number) => {
    setRemovedExpenseIds((prev) => (prev.includes(id) ? prev.filter((x) => x !== id) : [...prev, id]));
  };

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold text-ink">What-If Settlement Simulator</h1>
        <p className="text-xs text-muted">
          Test hypothetical expenses, exclusions, and algorithms in an isolated memory snapshot (zero DB mutations).
        </p>
      </div>

      <div className="bg-card border border-line rounded-xl p-5 space-y-4">
        <AlgorithmSelector value={strategy} onChange={setStrategy} />

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
          <div>
            <label htmlFor="sim-desc" className="block text-xs text-muted mb-1">
              Hypothetical Expense
            </label>
            <input
              id="sim-desc"
              type="text"
              value={tempDesc}
              onChange={(e) => setTempDesc(e.target.value)}
              className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
            />
          </div>
          <div>
            <label htmlFor="sim-amt" className="block text-xs text-muted mb-1">
              Amount (₹, 0 to skip)
            </label>
            <input
              id="sim-amt"
              type="number"
              min="0"
              step="0.01"
              value={tempAmount}
              onChange={(e) => setTempAmount(e.target.value)}
              className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm font-mono text-ink"
            />
          </div>
          <div>
            <label htmlFor="sim-payer" className="block text-xs text-muted mb-1">
              Paid By
            </label>
            <select
              id="sim-payer"
              value={tempPayerId || activeGroup.members[0]?.userId || ""}
              onChange={(e) => setTempPayerId(Number(e.target.value))}
              className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
            >
              {activeGroup.members.map((m) => (
                <option key={m.userId} value={m.userId}>
                  {m.name}
                </option>
              ))}
            </select>
          </div>
        </div>

        {(expensePage?.content?.length ?? 0) > 0 && (
          <div className="space-y-2">
            <p className="text-xs font-medium text-muted">Temporarily Exclude Existing Expenses:</p>
            <div className="flex flex-wrap gap-2">
              {expensePage!.content
                .filter((e) => e.status === "ACTIVE")
                .map((e) => {
                  const excluded = removedExpenseIds.includes(e.id);
                  return (
                    <button
                      key={e.id}
                      type="button"
                      onClick={() => toggleExpenseRemoval(e.id)}
                      className={`px-2.5 py-1 rounded-lg text-xs border transition-colors ${
                        excluded
                          ? "bg-red-500/20 border-red-500/40 text-red-300 line-through"
                          : "bg-surface border-line text-muted hover:text-ink"
                      }`}
                    >
                      {e.description} ({formatPaise(e.amountPaise)})
                    </button>
                  );
                })}
            </div>
          </div>
        )}

        <button
          type="button"
          onClick={() => simulateMutation.mutate()}
          disabled={simulateMutation.isPending}
          className="inline-flex items-center gap-2 px-4 py-2.5 rounded-lg text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500"
        >
          <FlaskConical className="w-4 h-4" />
          {simulateMutation.isPending ? "Simulating..." : "Run What-If Simulation"}
        </button>
      </div>

      {simResult && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          {[
            { title: "Baseline (Current Persisted State)", snap: simResult.baseline },
            { title: "Simulated Outcome", snap: simResult.simulated },
          ].map((col) => (
            <div key={col.title} className="bg-card border border-line rounded-xl p-5 space-y-4">
              <div className="flex items-center justify-between">
                <h3 className="text-sm font-semibold text-ink">{col.title}</h3>
                <span className="text-xs font-mono text-indigo-400">
                  {col.snap.minimizedTransferCount} transfers · {formatPaise(col.snap.totalVolumePaise)}
                </span>
              </div>
              <ul className="space-y-2 text-xs">
                {col.snap.transfers.length === 0 ? (
                  <li className="text-muted">All balanced (0 transfers).</li>
                ) : (
                  col.snap.transfers.map((t, i) => (
                    <li
                      key={i}
                      className="flex items-center justify-between px-3 py-2 rounded-lg bg-surface border border-line"
                    >
                      <span>
                        <strong>{t.from.name}</strong> → <strong>{t.to.name}</strong>
                      </span>
                      <span className="font-mono font-semibold text-emerald-400">{formatPaise(t.amountPaise)}</span>
                    </li>
                  ))
                )}
              </ul>
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
