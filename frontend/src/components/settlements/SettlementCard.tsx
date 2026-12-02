import { CheckCircle2, Download, QrCode, Send, ShieldAlert } from "lucide-react";
import type { SettlementDetail } from "../../types/api";
import { formatDateTime, formatPaise } from "../../utils/format";

const STATUS_BADGES: Record<string, string> = {
  PENDING: "bg-slate-500/20 text-slate-300 border-slate-500/30",
  INITIATED: "bg-indigo-500/20 text-indigo-300 border-indigo-500/30",
  PAYMENT_REPORTED: "bg-amber-500/20 text-amber-300 border-amber-500/30",
  CONFIRMED: "bg-emerald-500/20 text-emerald-300 border-emerald-500/30",
  DISPUTED: "bg-red-500/20 text-red-300 border-red-500/30",
  FAILED: "bg-red-500/20 text-red-300 border-red-500/30",
};

interface SettlementCardProps {
  settlement: SettlementDetail;
  currentUserId: number;
  onInitiateAndShowQr: (s: SettlementDetail) => void;
  onOpenReportModal: (s: SettlementDetail) => void;
  onConfirm: (s: SettlementDetail) => void;
  onOpenDisputeModal: (s: SettlementDetail) => void;
  onDownloadReceipt: (s: SettlementDetail) => void;
}

export function SettlementCard({
  settlement,
  currentUserId,
  onInitiateAndShowQr,
  onOpenReportModal,
  onConfirm,
  onOpenDisputeModal,
  onDownloadReceipt,
}: SettlementCardProps) {
  const isPayer = settlement.payer.id === currentUserId;
  const isReceiver = settlement.receiver.id === currentUserId;
  const isClosed = settlement.status === "CONFIRMED" || settlement.status === "FAILED";

  return (
    <article className="bg-card border border-line rounded-xl p-5 flex flex-col justify-between gap-4">
      <div className="flex items-start justify-between gap-3">
        <div className="space-y-1 min-w-0">
          <div className="flex items-center gap-2 flex-wrap">
            <span className={`text-[11px] font-mono px-2 py-0.5 rounded border ${STATUS_BADGES[settlement.status]}`}>
              {settlement.status}
            </span>
            <span className="text-xs text-muted">{settlement.groupName}</span>
          </div>
          <p className="text-sm text-ink">
            <span className="font-semibold">{settlement.payer.name}</span>{" "}
            <span className="text-muted">pays</span>{" "}
            <span className="font-semibold">{settlement.receiver.name}</span>
          </p>
          <p className="text-xs font-mono text-muted truncate">To UPI: {settlement.receiver.upiId}</p>
          {settlement.paymentReference && (
            <p className="text-xs font-mono text-amber-400">UTR: {settlement.paymentReference}</p>
          )}
          {settlement.disputeReason && (
            <p className="text-xs text-red-400">Dispute: {settlement.disputeReason}</p>
          )}
        </div>

        <span className="text-lg font-bold font-mono tabular-nums text-emerald-400 shrink-0">
          {formatPaise(settlement.amountPaise)}
        </span>
      </div>

      {settlement.paymentHistory.length > 0 && (
        <div className="bg-surface border border-line rounded-lg p-2.5 space-y-1">
          <p className="text-[10px] font-semibold uppercase tracking-wider text-muted">Audit Trail</p>
          {settlement.paymentHistory.slice(0, 2).map((h) => (
            <p key={h.id} className="text-[11px] text-muted flex justify-between gap-2">
              <span className="truncate">
                {h.status} by {h.submittedByName}
              </span>
              <span className="font-mono shrink-0">{formatDateTime(h.createdAt)}</span>
            </p>
          ))}
        </div>
      )}

      <div className="flex flex-wrap items-center gap-2">
        {!isClosed && isPayer && (
          <>
            <button
              type="button"
              onClick={() => onInitiateAndShowQr(settlement)}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-semibold bg-emerald-600 text-white hover:bg-emerald-500"
            >
              <QrCode className="w-3.5 h-3.5" /> Pay / QR
            </button>
            <button
              type="button"
              onClick={() => onOpenReportModal(settlement)}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-semibold bg-indigo-600 text-white hover:bg-indigo-500"
            >
              <Send className="w-3.5 h-3.5" /> Report UTR
            </button>
          </>
        )}

        {!isClosed && isReceiver && settlement.status === "PAYMENT_REPORTED" && (
          <button
            type="button"
            onClick={() => onConfirm(settlement)}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-semibold bg-emerald-600 text-white hover:bg-emerald-500"
          >
            <CheckCircle2 className="w-3.5 h-3.5" /> Confirm Receipt
          </button>
        )}

        {!isClosed &&
          (isPayer || isReceiver) &&
          settlement.status !== "PENDING" &&
          settlement.status !== "DISPUTED" && (
          <button
            type="button"
            onClick={() => onOpenDisputeModal(settlement)}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-semibold border border-red-500/40 text-red-400 hover:bg-red-500/10"
          >
            <ShieldAlert className="w-3.5 h-3.5" /> Dispute
          </button>
        )}

        <button
          type="button"
          onClick={() => onDownloadReceipt(settlement)}
          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-lg text-xs font-semibold border border-line text-ink hover:bg-surface ml-auto"
        >
          <Download className="w-3.5 h-3.5" /> Receipt PDF
        </button>
      </div>
    </article>
  );
}
