import { lazy, Suspense, useState } from "react";
import { useOutletContext } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import type { AppOutletContext } from "../components/layout/AppShell";
import { optimizationApi, settlementsApi } from "../api/endpoints";
import { downloadAuthorizedBlob } from "../api/client";
import { useAuth } from "../context/AuthContext";
import { useToast } from "../context/ToastContext";
import type { SettlementDetail } from "../types/api";
import { makeIdempotencyKey } from "../utils/format";
import { SettlementCard } from "../components/settlements/SettlementCard";
import { EmptyState, SpinnerBanner } from "../components/common/StateViews";

const QRCodeModal = lazy(() =>
  import("../components/settlements/QRCodeModal").then((m) => ({ default: m.QRCodeModal }))
);
const PaymentModal = lazy(() =>
  import("../components/settlements/PaymentModal").then((m) => ({ default: m.PaymentModal }))
);

export function SettlementsPage() {
  const { user } = useAuth();
  const { activeGroupId } = useOutletContext<AppOutletContext>();
  const { pushToast } = useToast();
  const queryClient = useQueryClient();

  const [qrTarget, setQrTarget] = useState<SettlementDetail | null>(null);
  const [modalState, setModalState] = useState<{ settlement: SettlementDetail; mode: "report" | "dispute" } | null>(
    null
  );

  const { data: settlements = [], isLoading } = useQuery({
    queryKey: ["settlements", activeGroupId],
    queryFn: () => settlementsApi.list(activeGroupId ?? undefined),
    enabled: Boolean(activeGroupId),
  });

  const generatePlanMutation = useMutation({
    mutationFn: () => optimizationApi.run(activeGroupId!, "GREEDY", true),
    onSuccess: () => {
      pushToast("Generated fresh settlement plan.");
      void queryClient.invalidateQueries({ queryKey: ["settlements", activeGroupId] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  const initiateMutation = useMutation({
    mutationFn: (s: SettlementDetail) => settlementsApi.initiate(s.id, makeIdempotencyKey()),
    onSuccess: (updated) => {
      setQrTarget(updated);
      void queryClient.invalidateQueries({ queryKey: ["settlements"] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  const reportMutation = useMutation({
    mutationFn: ({ id, ref, notes }: { id: number; ref: string; notes: string }) =>
      settlementsApi.report(id, { paymentReference: ref, idempotencyKey: makeIdempotencyKey(), notes }),
    onSuccess: () => {
      pushToast("Payment reference submitted for receiver confirmation.");
      void queryClient.invalidateQueries({ queryKey: ["settlements"] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  const confirmMutation = useMutation({
    mutationFn: (s: SettlementDetail) =>
      settlementsApi.confirm(s.id, { idempotencyKey: makeIdempotencyKey(), notes: "Confirmed by receiver" }),
    onSuccess: () => {
      pushToast("Settlement confirmed and locked.");
      void queryClient.invalidateQueries({ queryKey: ["settlements"] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  const disputeMutation = useMutation({
    mutationFn: ({ id, reason }: { id: number; reason: string }) =>
      settlementsApi.dispute(id, { reason, idempotencyKey: makeIdempotencyKey() }),
    onSuccess: () => {
      pushToast("Dispute recorded.", "info");
      void queryClient.invalidateQueries({ queryKey: ["settlements"] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  if (!activeGroupId) {
    return <EmptyState title="Select a Group" description="Select a group to view and settle UPI obligations." />;
  }
  if (isLoading) return <SpinnerBanner label="Loading settlements..." />;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-ink">Settlements &amp; UPI Verification</h1>
          <p className="text-xs text-muted">
            Explicit state machine: PENDING → INITIATED → PAYMENT_REPORTED → CONFIRMED
          </p>
        </div>
        <button
          type="button"
          onClick={() => generatePlanMutation.mutate()}
          disabled={generatePlanMutation.isPending}
          className="px-4 py-2 rounded-lg text-xs font-semibold bg-indigo-600 text-white hover:bg-indigo-500"
        >
          {generatePlanMutation.isPending ? "Recomputing..." : "Recompute Settlement Plan"}
        </button>
      </div>

      {settlements.length === 0 ? (
        <EmptyState
          title="No Settlement Obligations Found"
          description="Run the optimizer to generate minimized UPI settlements for this group."
          actionLabel="Generate Settlement Plan"
          onAction={() => generatePlanMutation.mutate()}
        />
      ) : (
        <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
          {settlements.map((s) => (
            <SettlementCard
              key={s.id}
              settlement={s}
              currentUserId={user?.id ?? -1}
              onInitiateAndShowQr={(item) => initiateMutation.mutate(item)}
              onOpenReportModal={(item) => setModalState({ settlement: item, mode: "report" })}
              onConfirm={(item) => confirmMutation.mutate(item)}
              onOpenDisputeModal={(item) => setModalState({ settlement: item, mode: "dispute" })}
              onDownloadReceipt={(item) =>
                void downloadAuthorizedBlob(`/api/v2/settlements/${item.id}/receipt`, `receipt-${item.id}.pdf`)
              }
            />
          ))}
        </div>
      )}

      <Suspense fallback={null}>
        {qrTarget && <QRCodeModal settlement={qrTarget} onClose={() => setQrTarget(null)} />}
        {modalState && (
          <PaymentModal
            settlement={modalState.settlement}
            mode={modalState.mode}
            submitting={reportMutation.isPending || disputeMutation.isPending}
            onClose={() => setModalState(null)}
            onSubmitReport={async (ref, notes) => {
              await reportMutation.mutateAsync({ id: modalState.settlement.id, ref, notes });
            }}
            onSubmitDispute={async (reason) => {
              await disputeMutation.mutateAsync({ id: modalState.settlement.id, reason });
            }}
          />
        )}
      </Suspense>
    </div>
  );
}
