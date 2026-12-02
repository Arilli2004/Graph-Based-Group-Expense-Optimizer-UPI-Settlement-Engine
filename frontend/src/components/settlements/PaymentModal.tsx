import { useEffect, useRef, useState } from "react";
import { X } from "lucide-react";
import type { SettlementDetail } from "../../types/api";
import { formatPaise } from "../../utils/format";

export function PaymentModal({
  settlement,
  mode,
  submitting,
  onClose,
  onSubmitReport,
  onSubmitDispute,
}: {
  settlement: SettlementDetail | null;
  mode: "report" | "dispute";
  submitting: boolean;
  onClose: () => void;
  onSubmitReport: (reference: string, notes: string) => Promise<void>;
  onSubmitDispute: (reason: string) => Promise<void>;
}) {
  const [reference, setReference] = useState("");
  const [notes, setNotes] = useState("");
  const closeBtnRef = useRef<HTMLButtonElement | null>(null);

  useEffect(() => {
    if (!settlement) return;
    const prevFocused = document.activeElement as HTMLElement | null;
    closeBtnRef.current?.focus();
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => {
      window.removeEventListener("keydown", onKeyDown);
      prevFocused?.focus();
    };
  }, [settlement, onClose]);

  if (!settlement) return null;

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (mode === "report") {
      await onSubmitReport(reference, notes);
    } else {
      await onSubmitDispute(notes);
    }
    setReference("");
    setNotes("");
    onClose();
  };

  return (
    <div
      className="fixed inset-0 z-50 bg-black/65 flex items-center justify-center p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="payment-modal-title"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="bg-card border border-line rounded-2xl max-w-md w-full p-6 space-y-4 shadow-2xl">
        <div className="flex items-center justify-between">
          <div>
            <h3 id="payment-modal-title" className="text-base font-bold text-ink">
              {mode === "report" ? "Report UPI Payment Reference" : "Report Payment Dispute"}
            </h3>
            <p className="text-xs text-muted">
              {settlement.payer.name} → {settlement.receiver.name} ({formatPaise(settlement.amountPaise)})
            </p>
          </div>
          <button
            ref={closeBtnRef}
            type="button"
            onClick={onClose}
            className="text-muted hover:text-ink rounded-md p-1 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-indigo-400"
            aria-label="Close modal"
          >
            <X className="w-5 h-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-3">
          {mode === "report" ? (
            <>
              <div>
                <label htmlFor="upi-utr" className="block text-xs font-medium text-muted mb-1">
                  UPI Reference / UTR Number
                </label>
                <input
                  id="upi-utr"
                  type="text"
                  required
                  minLength={4}
                  value={reference}
                  onChange={(e) => setReference(e.target.value)}
                  placeholder="e.g. 432918274910"
                  className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm font-mono text-ink"
                />
              </div>
              <div>
                <label htmlFor="upi-notes" className="block text-xs font-medium text-muted mb-1">
                  Notes (optional)
                </label>
                <input
                  id="upi-notes"
                  type="text"
                  value={notes}
                  onChange={(e) => setNotes(e.target.value)}
                  placeholder="Paid via GPay"
                  className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
                />
              </div>
            </>
          ) : (
            <div>
              <label htmlFor="dispute-reason" className="block text-xs font-medium text-muted mb-1">
                Dispute Reason
              </label>
              <textarea
                id="dispute-reason"
                required
                rows={3}
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                placeholder="Explain why the payment reference could not be verified..."
                className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
              />
            </div>
          )}

          <div className="flex justify-end gap-2 pt-2">
            <button type="button" onClick={onClose} className="px-4 py-2 rounded-lg text-xs font-semibold text-muted hover:text-ink">
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className={`px-4 py-2 rounded-lg text-xs font-semibold text-white ${
                mode === "report" ? "bg-indigo-600 hover:bg-indigo-500" : "bg-red-600 hover:bg-red-500"
              }`}
            >
              {submitting ? "Submitting..." : mode === "report" ? "Submit Reference" : "Submit Dispute"}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
