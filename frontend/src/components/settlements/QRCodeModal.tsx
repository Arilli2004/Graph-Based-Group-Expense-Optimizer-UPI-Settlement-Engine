import { useEffect, useRef } from "react";
import { Copy, ExternalLink, X } from "lucide-react";
import { QRCodeSVG } from "qrcode.react";
import { useToast } from "../../context/ToastContext";
import type { SettlementDetail } from "../../types/api";
import { formatPaise } from "../../utils/format";

export function QRCodeModal({
  settlement,
  onClose,
}: {
  settlement: SettlementDetail | null;
  onClose: () => void;
}) {
  const { pushToast } = useToast();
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

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(settlement.upiDeepLink);
      pushToast("UPI deep link copied to clipboard.");
    } catch {
      pushToast("Unable to copy automatically.", "error");
    }
  };

  return (
    <div
      className="fixed inset-0 z-50 bg-black/65 flex items-center justify-center p-4"
      role="dialog"
      aria-modal="true"
      aria-labelledby="qr-modal-title"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
    >
      <div className="bg-card border border-line rounded-2xl max-w-sm w-full p-6 space-y-4 shadow-2xl">
        <div className="flex items-center justify-between">
          <div>
            <h3 id="qr-modal-title" className="text-base font-bold text-ink">
              Scan &amp; Pay via UPI
            </h3>
            <p className="text-xs text-muted">
              {settlement.payer.name} → {settlement.receiver.name}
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

        <div
          className="bg-white rounded-xl p-4 flex flex-col items-center gap-2"
          role="img"
          aria-label={`UPI payment QR code for ${formatPaise(settlement.amountPaise)} to ${settlement.receiver.upiId}`}
        >
          <QRCodeSVG value={settlement.upiDeepLink} size={184} />
          <p className="text-lg font-bold font-mono text-emerald-700">{formatPaise(settlement.amountPaise)}</p>
          <p className="text-xs font-mono text-slate-600">{settlement.receiver.upiId}</p>
        </div>

        <p className="text-[11px] text-amber-400 bg-amber-500/10 border border-amber-500/30 rounded-lg p-2.5">
          Scanning or opening a UPI app does not confirm payment. Submit your UTR/reference ID after paying so{" "}
          {settlement.receiver.name} can confirm receipt.
        </p>

        <div className="flex items-center gap-2">
          <a
            href={settlement.upiDeepLink}
            className="flex-1 inline-flex items-center justify-center gap-1.5 py-2.5 px-3 rounded-lg text-xs font-semibold bg-emerald-600 text-white hover:bg-emerald-500"
          >
            <ExternalLink className="w-3.5 h-3.5" /> Open UPI App
          </a>
          <button
            type="button"
            onClick={() => void handleCopy()}
            className="inline-flex items-center gap-1.5 py-2.5 px-3 rounded-lg text-xs font-semibold border border-line text-ink hover:bg-surface"
          >
            <Copy className="w-3.5 h-3.5" /> Copy Link
          </button>
        </div>
      </div>
    </div>
  );
}
