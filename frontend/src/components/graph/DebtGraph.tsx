import { useEffect, useRef } from "react";
import { Network, type Edge, type Node } from "vis-network";
import { DataSet } from "vis-data";
import type { BalanceV2, DebtCycleDto, GraphEdgeV2, SettlementItemV2 } from "../../types/api";
import { formatPaise } from "../../utils/format";

interface DebtGraphProps {
  title: string;
  mode: "before" | "after";
  balances: BalanceV2[];
  rawEdges: GraphEdgeV2[];
  settlements: SettlementItemV2[];
  cycles: DebtCycleDto[];
  highlightedNodeIds?: number[];
  onSelectNode?: (balance: BalanceV2) => void;
}

export function DebtGraph({
  title,
  mode,
  balances,
  rawEdges,
  settlements,
  cycles,
  highlightedNodeIds = [],
  onSelectNode,
}: DebtGraphProps) {
  const containerRef = useRef<HTMLDivElement | null>(null);

  useEffect(() => {
    const el = containerRef.current;
    if (!el) return;

    const cycleEdgeKeys = new Set<string>();
    cycles.forEach((c) => {
      for (let i = 0; i < c.cycleNodeIds.length - 1; i++) {
        cycleEdgeKeys.add(`${c.cycleNodeIds[i]}->${c.cycleNodeIds[i + 1]}`);
      }
    });

    const nodes = new DataSet<Node>(
      balances.map((b): Node => {
        const isHighlighted = highlightedNodeIds.includes(b.user.id);
        const bg =
          b.status === "CREDITOR"
            ? "#064e3b"
            : b.status === "DEBTOR"
              ? "#7f1d1d"
              : "#1e293b";
        const border = isHighlighted
          ? "#f59e0b"
          : b.status === "CREDITOR"
            ? "#10b981"
            : b.status === "DEBTOR"
              ? "#ef4444"
              : "#64748b";
        const shortName = b.user.name.split(" ")[0];
        const sign = b.netBalancePaise > 0 ? "+" : "";
        return {
          id: b.user.id,
          label: `${shortName}\n(${sign}${formatPaise(b.netBalancePaise)})`,
          title: `${b.user.name} (${b.user.upiId}) • ${formatPaise(b.netBalancePaise)}`,
          shape: "box",
          margin: { top: 10, right: 12, bottom: 10, left: 12 },
          borderWidth: isHighlighted ? 3.5 : 2,
          color: { background: bg, border, highlight: { background: bg, border: "#6366f1" } },
          font: { color: "#f8fafc", size: 12, face: "Inter, sans-serif" },
          shapeProperties: { borderRadius: 10 },
        };
      })
    );

    const edges =
      mode === "before"
        ? new DataSet<Edge>(
            rawEdges.map((edge, idx): Edge => {
              const isCycle = cycleEdgeKeys.has(`${edge.from.id}->${edge.to.id}`);
              return {
                id: `raw-${idx}`,
                from: edge.from.id,
                to: edge.to.id,
                label: formatPaise(edge.amountPaise),
                arrows: { to: { enabled: true, scaleFactor: 0.85 } },
                dashes: isCycle,
                width: isCycle ? 2.8 : 1.8,
                color: { color: isCycle ? "#ef4444" : "#64748b", highlight: "#6366f1" },
                font: {
                  size: 11,
                  face: "JetBrains Mono, monospace",
                  color: isCycle ? "#fca5a5" : "#cbd5e1",
                  background: "#0b1020",
                  strokeWidth: 0,
                },
                smooth: { enabled: true, type: "curvedCW", roundness: 0.16 },
              };
            })
          )
        : new DataSet<Edge>(
            settlements.map((tx, idx): Edge => ({
              id: `opt-${idx}`,
              from: tx.from.id,
              to: tx.to.id,
              label: formatPaise(tx.amountPaise),
              arrows: { to: { enabled: true, scaleFactor: 0.95 } },
              dashes: false,
              width: 2.8,
              color: { color: "#6366f1", highlight: "#10b981" },
              font: {
                size: 11,
                face: "JetBrains Mono, monospace",
                color: "#c7d2fe",
                background: "#0b1020",
                strokeWidth: 0,
              },
              smooth: { enabled: true, type: "curvedCW", roundness: 0.14 },
            }))
          );

    const network = new Network(
      el,
      { nodes, edges },
      {
        layout: { randomSeed: 42 },
        physics: {
          enabled: true,
          solver: "repulsion",
          repulsion: { nodeDistance: 165, springLength: 155, springConstant: 0.04 },
          stabilization: { iterations: 100 },
        },
        interaction: { hover: true, zoomView: false },
      }
    );

    if (onSelectNode) {
      network.on("click", (params) => {
        if (params.nodes && params.nodes.length > 0) {
          const clickedId = Number(params.nodes[0]);
          const found = balances.find((b) => b.user.id === clickedId);
          if (found) onSelectNode(found);
        }
      });
    }

    return () => {
      network.destroy();
    };
  }, [balances, cycles, highlightedNodeIds, mode, onSelectNode, rawEdges, settlements]);

  const edgeCount = mode === "before" ? rawEdges.length : settlements.length;

  return (
    <section
      className="bg-card border border-line rounded-xl overflow-hidden"
      role="region"
      aria-label={`${title}: ${edgeCount} ${mode === "before" ? "raw edges" : "transfers"} across ${balances.length} members`}
    >
      <div className="px-4 py-3 border-b border-line flex items-center justify-between">
        <h2 className="text-xs font-semibold text-ink">{title}</h2>
        <span
          className={`text-[11px] font-mono px-2 py-0.5 rounded ${
            mode === "before" ? "bg-red-500/15 text-red-300" : "bg-emerald-500/15 text-emerald-300"
          }`}
        >
          {edgeCount} {mode === "before" ? "raw edges" : "transfers"}
        </span>
      </div>
      <div ref={containerRef} className="w-full h-80 bg-canvas" />
      <p className="sr-only">
        Interactive debt graph with {balances.length} members and {edgeCount}{" "}
        {mode === "before" ? "raw pairwise debts" : "simplified settlement transfers"}.
      </p>
    </section>
  );
}
