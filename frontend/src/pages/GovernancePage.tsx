import { useOutletContext } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ShieldAlert, History } from "lucide-react";
import type { AppOutletContext } from "../components/layout/AppShell";
import { governanceApi } from "../api/endpoints";
import { useAuth } from "../context/AuthContext";
import { useToast } from "../context/ToastContext";
import type { FraudEventStatus } from "../types/api";
import { formatDateTime } from "../utils/format";
import { EmptyState, SpinnerBanner } from "../components/common/StateViews";

const RISK_STYLES: Record<string, string> = {
  LOW_RISK: "bg-emerald-500/15 text-emerald-300 border-emerald-500/30",
  MEDIUM_RISK: "bg-amber-500/15 text-amber-300 border-amber-500/30",
  HIGH_RISK: "bg-red-500/15 text-red-300 border-red-500/30",
};

export function GovernancePage() {
  const { user } = useAuth();
  const { groups, activeGroupId } = useOutletContext<AppOutletContext>();
  const { pushToast } = useToast();
  const queryClient = useQueryClient();

  const activeGroup = groups.find((g) => g.id === activeGroupId) ?? null;
  const isPlatformAdmin = user?.platformRole === "ADMIN";
  const isGroupAdmin =
    isPlatformAdmin ||
    activeGroup?.currentUserRole === "OWNER" ||
    activeGroup?.currentUserRole === "ADMIN";

  const { data: fraudEvents = [], isLoading: loadingFraud } = useQuery({
    queryKey: ["fraud", isPlatformAdmin ? "all" : activeGroupId],
    queryFn: () => (isPlatformAdmin ? governanceApi.allFraud() : governanceApi.groupFraud(activeGroupId!)),
    enabled: Boolean(isPlatformAdmin || (activeGroupId && isGroupAdmin)),
  });

  const { data: auditPage, isLoading: loadingAudit } = useQuery({
    queryKey: ["audit", activeGroupId],
    queryFn: () => governanceApi.auditLogs(activeGroupId!),
    enabled: Boolean(activeGroupId),
  });

  const reviewMutation = useMutation({
    mutationFn: ({ id, status }: { id: number; status: FraudEventStatus }) =>
      governanceApi.reviewFraud(id, status, "Reviewed in Governance Dashboard"),
    onSuccess: () => {
      pushToast("Fraud event status updated.");
      void queryClient.invalidateQueries({ queryKey: ["fraud"] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  if (!activeGroupId && !isPlatformAdmin) {
    return <EmptyState title="Select a Group" description="Select a group to inspect audit logs and fraud alerts." />;
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-xl font-bold text-ink">Fraud Detection &amp; Audit History</h1>
        <p className="text-xs text-muted">
          Anomaly risk scores (0–100) are investigative signals—never automatic accusations—paired with an immutable audit trail.
        </p>
      </div>

      {isGroupAdmin && (
        <section className="bg-card border border-line rounded-xl overflow-hidden">
          <div className="px-5 py-4 border-b border-line flex items-center gap-2">
            <ShieldAlert className="w-4 h-4 text-amber-400" />
            <h2 className="text-sm font-semibold text-ink">Flagged Anomaly Events ({fraudEvents.length})</h2>
          </div>

          {loadingFraud ? (
            <SpinnerBanner label="Loading anomaly events..." />
          ) : fraudEvents.length === 0 ? (
            <p className="p-6 text-sm text-muted text-center">No suspicious activity flags recorded.</p>
          ) : (
            <div className="divide-y divide-line">
              {fraudEvents.map((ev) => (
                <div key={ev.id} className="p-4 flex flex-wrap items-start justify-between gap-4">
                  <div className="space-y-1">
                    <div className="flex items-center gap-2 flex-wrap">
                      <span className={`text-[10px] font-mono px-2 py-0.5 rounded border ${RISK_STYLES[ev.riskLevel]}`}>
                        {ev.riskLevel} ({ev.riskScore}/100)
                      </span>
                      <span className="text-[10px] font-mono px-2 py-0.5 rounded bg-surface border border-line text-muted">
                        {ev.status}
                      </span>
                      <span className="text-xs font-semibold text-ink">{ev.title}</span>
                    </div>
                    <p className="text-xs text-muted">{ev.description}</p>
                  </div>

                  {isPlatformAdmin && ev.status === "OPEN" && (
                    <div className="flex items-center gap-2">
                      <button
                        type="button"
                        onClick={() => reviewMutation.mutate({ id: ev.id, status: "DISMISSED" })}
                        className="px-2.5 py-1 rounded-lg text-xs border border-line text-muted hover:text-ink"
                      >
                        Dismiss
                      </button>
                      <button
                        type="button"
                        onClick={() => reviewMutation.mutate({ id: ev.id, status: "CONFIRMED_ISSUE" })}
                        className="px-2.5 py-1 rounded-lg text-xs bg-red-600 text-white hover:bg-red-500"
                      >
                        Confirm Issue
                      </button>
                    </div>
                  )}
                </div>
              ))}
            </div>
          )}
        </section>
      )}

      {activeGroupId && (
        <section className="bg-card border border-line rounded-xl overflow-hidden">
          <div className="px-5 py-4 border-b border-line flex items-center gap-2">
            <History className="w-4 h-4 text-indigo-400" />
            <h2 className="text-sm font-semibold text-ink">Group Audit Trail</h2>
          </div>

          {loadingAudit ? (
            <SpinnerBanner label="Loading audit log..." />
          ) : (auditPage?.content?.length ?? 0) === 0 ? (
            <p className="p-6 text-sm text-muted text-center">No audit entries yet.</p>
          ) : (
            <div className="divide-y divide-line">
              {auditPage!.content.map((log) => (
                <div key={log.id} className="px-5 py-3 flex flex-wrap items-center justify-between gap-2 text-xs">
                  <div>
                    <span className="font-mono text-indigo-400 mr-2">{log.action}</span>
                    <span className="text-ink">{log.summary}</span>
                    {log.actorEmail && <span className="text-muted ml-2">by {log.actorEmail}</span>}
                  </div>
                  <span className="font-mono text-muted">{formatDateTime(log.createdAt)}</span>
                </div>
              ))}
            </div>
          )}
        </section>
      )}
    </div>
  );
}
