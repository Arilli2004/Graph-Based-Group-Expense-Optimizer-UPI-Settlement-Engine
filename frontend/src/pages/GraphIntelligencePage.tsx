import { lazy, Suspense, useCallback, useState } from "react";
import { useOutletContext } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Play } from "lucide-react";
import type { AppOutletContext } from "../components/layout/AppShell";
import { optimizationApi } from "../api/endpoints";
import { useToast } from "../context/ToastContext";
import type { BalanceV2, SettlementStrategyType } from "../types/api";
import { formatPaise } from "../utils/format";
import { AlgorithmSelector } from "../components/graph/AlgorithmSelector";
import { CycleHighlight } from "../components/graph/CycleHighlight";
import { ExecutionTimeline } from "../components/graph/ExecutionTimeline";
import { EmptyState, ErrorBanner, SpinnerBanner } from "../components/common/StateViews";

const DebtGraph = lazy(() =>
  import("../components/graph/DebtGraph").then((m) => ({ default: m.DebtGraph }))
);

export function GraphIntelligencePage() {
  const { activeGroupId } = useOutletContext<AppOutletContext>();
  const { pushToast } = useToast();
  const queryClient = useQueryClient();

  const [strategy, setStrategy] = useState<SettlementStrategyType>("GREEDY");
  const [selectedNode, setSelectedNode] = useState<BalanceV2 | null>(null);
  const [highlightedNodeIds, setHighlightedNodeIds] = useState<number[]>([]);

  const { data: graph, isLoading, error, refetch } = useQuery({
    queryKey: ["optimization", activeGroupId, strategy],
    queryFn: () => optimizationApi.getGraph(activeGroupId!, strategy),
    enabled: Boolean(activeGroupId),
  });

  const persistPlanMutation = useMutation({
    mutationFn: () => optimizationApi.run(activeGroupId!, strategy, true),
    onSuccess: (plan) => {
      pushToast(`Saved ${plan.strategy} settlement plan #${plan.planId} (${plan.minimizedCount} transfers).`);
      void queryClient.invalidateQueries({ queryKey: ["settlements"] });
      void queryClient.invalidateQueries({ queryKey: ["optimization", activeGroupId] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  const handleStepActors = useCallback((ids: number[]) => {
    setHighlightedNodeIds(ids);
  }, []);

  if (!activeGroupId) {
    return <EmptyState title="Select a Group" description="Choose or create an expense group to inspect its debt graph." />;
  }
  if (isLoading) return <SpinnerBanner label="Running graph optimizer & DFS cycle detection..." />;
  if (error || !graph) return <ErrorBanner message={(error as Error)?.message || "Failed to load graph."} onRetry={() => void refetch()} />;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-xl font-bold text-ink">Graph Intelligence &amp; Algorithm Comparison</h1>
          <p className="text-xs text-muted">
            Comparing raw pairwise debts ({graph.rawEdgeCount} edges) vs. {graph.strategy} settlement ({graph.minimizedCount} transfers)
          </p>
        </div>

        <button
          type="button"
          onClick={() => persistPlanMutation.mutate()}
          disabled={persistPlanMutation.isPending}
          className="inline-flex items-center gap-2 px-4 py-2 rounded-lg text-xs font-semibold bg-emerald-600 text-white hover:bg-emerald-500 disabled:opacity-50"
        >
          <Play className="w-3.5 h-3.5" />
          {persistPlanMutation.isPending ? "Generating Plan..." : "Generate & Save Settlement Plan"}
        </button>
      </div>

      <div className="flex flex-wrap items-center justify-between gap-3 bg-card border border-line rounded-xl p-4">
        <AlgorithmSelector value={strategy} onChange={setStrategy} />
        <div className="flex items-center gap-4 text-xs font-mono">
          <span className="text-muted">
            Saved: <strong className="text-emerald-400">{graph.transactionsSaved} tx</strong>
          </span>
          <span className="text-muted">
            Time: <strong className="text-indigo-400">{graph.executionTimeMs} ms</strong>
          </span>
          <span className="text-muted">
            Optimal: <strong className="text-ink">{graph.exactOptimal ? "PROVEN EXACT" : "HEURISTIC"}</strong>
          </span>
        </div>
      </div>

      <CycleHighlight cycles={graph.detectedCycles} />

      <Suspense fallback={<SpinnerBanner label="Loading interactive debt graph..." />}>
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <DebtGraph
            title="Before: Raw Pairwise Debt Web"
            mode="before"
            balances={graph.netBalances}
            rawEdges={graph.rawDebtEdges}
            settlements={graph.settlements}
            cycles={graph.detectedCycles}
            highlightedNodeIds={highlightedNodeIds}
            onSelectNode={setSelectedNode}
          />
          <DebtGraph
            title={`After: ${graph.strategy} Minimum Cash Flow`}
            mode="after"
            balances={graph.netBalances}
            rawEdges={graph.rawDebtEdges}
            settlements={graph.settlements}
            cycles={graph.detectedCycles}
            highlightedNodeIds={highlightedNodeIds}
            onSelectNode={setSelectedNode}
          />
        </div>
      </Suspense>

      {selectedNode && (
        <div className="bg-card border border-indigo-500/40 rounded-xl p-4 flex flex-wrap items-center justify-between gap-3">
          <div>
            <p className="text-sm font-semibold text-ink">
              Node Inspector: {selectedNode.user.name}
            </p>
            <p className="text-xs font-mono text-muted">UPI: {selectedNode.user.upiId}</p>
          </div>
          <div className="text-right">
            <span className="text-xs text-muted block">{selectedNode.status}</span>
            <span
              className={`text-base font-bold font-mono ${
                selectedNode.netBalancePaise >= 0 ? "text-emerald-400" : "text-red-400"
              }`}
            >
              {formatPaise(selectedNode.netBalancePaise)}
            </span>
          </div>
        </div>
      )}

      <ExecutionTimeline steps={graph.executionSteps} onActiveStepChange={handleStepActors} />

      {/* Algorithm Comparison Benchmark Table */}
      <div className="bg-card border border-line rounded-xl overflow-hidden">
        <div className="px-5 py-4 border-b border-line">
          <h3 className="text-sm font-semibold text-ink">Live Algorithm Benchmark Comparison</h3>
          <p className="text-xs text-muted">Real measured JVM execution metrics on current group balances</p>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-left text-xs">
            <thead className="bg-surface text-muted uppercase font-mono">
              <tr>
                <th className="px-4 py-3">Strategy</th>
                <th className="px-4 py-3">Transfers</th>
                <th className="px-4 py-3">Iterations</th>
                <th className="px-4 py-3">Execution (ms)</th>
                <th className="px-4 py-3">Guarantee</th>
                <th className="px-4 py-3">Notes</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-line">
              {graph.benchmarks.map((b) => (
                <tr key={b.strategy} className="hover:bg-surface/40">
                  <td className="px-4 py-3 font-mono font-semibold text-ink">{b.strategy}</td>
                  <td className="px-4 py-3 font-mono">{b.supported ? b.transactionCount : "—"}</td>
                  <td className="px-4 py-3 font-mono">{b.supported ? b.iterations : "—"}</td>
                  <td className="px-4 py-3 font-mono text-indigo-400">{b.supported ? b.executionTimeMs : "—"}</td>
                  <td className="px-4 py-3">
                    <span
                      className={`px-2 py-0.5 rounded font-mono text-[10px] ${
                        b.exactOptimal ? "bg-emerald-500/15 text-emerald-300" : "bg-amber-500/15 text-amber-300"
                      }`}
                    >
                      {b.exactOptimal ? "EXACT" : "HEURISTIC"}
                    </span>
                  </td>
                  <td className="px-4 py-3 text-muted">{b.note}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
