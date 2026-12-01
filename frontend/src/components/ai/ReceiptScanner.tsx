import { useEffect, useState } from "react";
import { AlertTriangle, CheckCircle2 } from "lucide-react";
import type { ExpenseCategory, GroupMemberDto, ReceiptScan, SplitType } from "../../types/api";
import { formatPaise, rupeesToPaise } from "../../utils/format";

export function ReceiptScanner({
  receipt,
  members,
  approving,
  onApprove,
}: {
  receipt: ReceiptScan;
  members: GroupMemberDto[];
  approving: boolean;
  onApprove: (payload: {
    description: string;
    amountPaise: number;
    paidByUserId: number;
    splitType: SplitType;
    category: ExpenseCategory;
    participantUserIds: number[];
  }) => Promise<void>;
}) {
  const [description, setDescription] = useState(receipt.merchantName || receipt.originalFilename);
  const [amountRupees, setAmountRupees] = useState(
    receipt.totalPaise ? (receipt.totalPaise / 100).toFixed(2) : ""
  );
  const [paidByUserId, setPaidByUserId] = useState(members[0]?.userId ?? 0);
  const [category, setCategory] = useState<ExpenseCategory>("GROCERIES");

  useEffect(() => {
    setDescription(receipt.merchantName || receipt.originalFilename);
    setAmountRupees(receipt.totalPaise ? (receipt.totalPaise / 100).toFixed(2) : "");
  }, [receipt]);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const paise = rupeesToPaise(parseFloat(amountRupees || "0") || 0);
    if (paise <= 0) return;
    await onApprove({
      description: description.trim(),
      amountPaise: paise,
      paidByUserId,
      splitType: "EQUAL",
      category,
      participantUserIds: members.map((m) => m.userId),
    });
  };

  return (
    <div className="bg-card border border-line rounded-xl p-5 space-y-4">
      <div className="flex items-start justify-between gap-3">
        <div>
          <h4 className="text-sm font-semibold text-ink">
            {receipt.merchantName || receipt.originalFilename}
          </h4>
          <p className="text-xs text-muted">
            Date: {receipt.purchaseDate || "Unknown"} · OCR Confidence:{" "}
            {receipt.ocrConfidence !== null ? `${Math.round(receipt.ocrConfidence * 100)}%` : "N/A"}
          </p>
        </div>
        <span className="text-xs font-mono px-2.5 py-1 rounded bg-surface border border-line text-indigo-400">
          {receipt.status}
        </span>
      </div>

      {receipt.validationWarnings.length > 0 && (
        <div className="bg-amber-500/10 border border-amber-500/30 rounded-lg p-3 space-y-1">
          {receipt.validationWarnings.map((w, i) => (
            <p key={i} className="text-xs text-amber-300 flex items-start gap-2">
              <AlertTriangle className="w-3.5 h-3.5 shrink-0 mt-0.5" />
              <span>{w}</span>
            </p>
          ))}
        </div>
      )}

      {receipt.items.length > 0 && (
        <div className="bg-surface border border-line rounded-lg p-3 space-y-1.5">
          <p className="text-xs font-semibold text-muted uppercase tracking-wider">Extracted Line Items</p>
          {receipt.items.map((item) => (
            <div key={item.id} className="flex justify-between text-xs text-ink">
              <span>
                {item.itemName} (×{item.quantity})
              </span>
              <span className="font-mono">{formatPaise(item.lineTotalPaise)}</span>
            </div>
          ))}
        </div>
      )}

      {receipt.status === "APPROVED" ? (
        <div className="flex items-center gap-2 text-xs text-emerald-400 font-semibold">
          <CheckCircle2 className="w-4 h-4" />
          <span>Approved and saved as Expense #{receipt.approvedExpenseId}</span>
        </div>
      ) : receipt.status === "REJECTED" ? (
        <div className="flex items-center gap-2 text-xs text-red-400 font-semibold">
          <AlertTriangle className="w-4 h-4" />
          <span>This receipt was rejected and cannot be converted into an expense.</span>
        </div>
      ) : (
        <form onSubmit={handleSubmit} className="space-y-3 pt-2 border-t border-line">
          <p className="text-xs font-semibold text-ink">Review &amp; Approve to Create Expense</p>
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <input
              type="text"
              required
              value={description}
              onChange={(e) => setDescription(e.target.value)}
              placeholder="Expense description"
              className="rounded-lg bg-surface border border-line px-3 py-2 text-xs text-ink"
            />
            <input
              type="number"
              step="0.01"
              min="0.01"
              required
              value={amountRupees}
              onChange={(e) => setAmountRupees(e.target.value)}
              placeholder="Verified total (₹)"
              className="rounded-lg bg-surface border border-line px-3 py-2 text-xs font-mono text-ink"
            />
            <select
              value={paidByUserId}
              onChange={(e) => setPaidByUserId(Number(e.target.value))}
              className="rounded-lg bg-surface border border-line px-3 py-2 text-xs text-ink"
            >
              {members.map((m) => (
                <option key={m.userId} value={m.userId}>
                  Paid by {m.name}
                </option>
              ))}
            </select>
            <select
              value={category}
              onChange={(e) => setCategory(e.target.value as ExpenseCategory)}
              className="rounded-lg bg-surface border border-line px-3 py-2 text-xs text-ink"
            >
              <option value="GROCERIES">GROCERIES</option>
              <option value="FOOD">FOOD</option>
              <option value="UTILITIES">UTILITIES</option>
              <option value="SHOPPING">SHOPPING</option>
              <option value="GENERAL">GENERAL</option>
            </select>
          </div>
          <button
            type="submit"
            disabled={approving}
            className="w-full py-2 rounded-lg text-xs font-semibold bg-emerald-600 text-white hover:bg-emerald-500 disabled:opacity-50"
          >
            {approving ? "Approving..." : "Approve & Record Expense"}
          </button>
        </form>
      )}
    </div>
  );
}
