import { useEffect, useRef, useState } from "react";
import type { ExpenseCategory, ExpenseV2, GroupMemberDto, SplitType } from "../../types/api";
import { rupeesToPaise } from "../../utils/format";
import { SplitCalculator } from "./SplitCalculator";

const CATEGORIES: ExpenseCategory[] = [
  "GENERAL",
  "FOOD",
  "UTILITIES",
  "GROCERIES",
  "TRANSPORT",
  "ENTERTAINMENT",
  "RENT",
  "SHOPPING",
  "TRAVEL",
  "HEALTH",
];

interface ExpenseFormProps {
  members: GroupMemberDto[];
  initialExpense?: ExpenseV2 | null;
  submitting: boolean;
  onCancelEdit?: () => void;
  onSubmit: (payload: {
    description: string;
    amountPaise: number;
    paidByUserId: number;
    splitType: SplitType;
    category: ExpenseCategory;
    notes?: string;
    participantUserIds?: number[];
    exactSplitsPaise?: Record<number, number>;
  }) => Promise<void>;
}

export function ExpenseForm({
  members,
  initialExpense,
  submitting,
  onCancelEdit,
  onSubmit,
}: ExpenseFormProps) {
  const [description, setDescription] = useState("");
  const [amountStr, setAmountStr] = useState("");
  const [paidByUserId, setPaidByUserId] = useState<number>(members[0]?.userId ?? 0);
  const [splitType, setSplitType] = useState<SplitType>("EQUAL");
  const [category, setCategory] = useState<ExpenseCategory>("GENERAL");
  const [notes, setNotes] = useState("");
  const [selectedIds, setSelectedIds] = useState<number[]>(members.map((m) => m.userId));
  const [exactSplitsPaise, setExactSplitsPaise] = useState<Record<number, number>>({});
  const [exactDraftStrings, setExactDraftStrings] = useState<Record<number, string>>({});
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const wasEditingRef = useRef(false);

  useEffect(() => {
    setErrorMsg(null);
    if (initialExpense) {
      wasEditingRef.current = true;
      setDescription(initialExpense.description);
      setAmountStr((initialExpense.amountPaise / 100).toFixed(2));
      setPaidByUserId(initialExpense.paidBy.id);
      setSplitType(initialExpense.splitType);
      setCategory(initialExpense.category);
      setNotes(initialExpense.notes ?? "");
      setSelectedIds(initialExpense.splits.map((s) => s.user.id));
      const exactMap: Record<number, number> = {};
      const draftMap: Record<number, string> = {};
      initialExpense.splits.forEach((s) => {
        exactMap[s.user.id] = s.owedPaise;
        draftMap[s.user.id] = (s.owedPaise / 100).toFixed(2);
      });
      setExactSplitsPaise(exactMap);
      setExactDraftStrings(draftMap);
    } else {
      if (wasEditingRef.current) {
        wasEditingRef.current = false;
        setDescription("");
        setAmountStr("");
        setSplitType("EQUAL");
        setCategory("GENERAL");
        setNotes("");
        setExactSplitsPaise({});
        setExactDraftStrings({});
      }
      setPaidByUserId((prev) => (members.some((m) => m.userId === prev) ? prev : members[0]?.userId ?? 0));
      setSelectedIds(members.map((m) => m.userId));
    }
  }, [initialExpense, members]);

  const amountPaise = rupeesToPaise(parseFloat(amountStr || "0") || 0);

  const handleToggleParticipant = (userId: number) => {
    setSelectedIds((prev) =>
      prev.includes(userId) ? prev.filter((id) => id !== userId) : [...prev, userId]
    );
  };

  const handleDistributeEqually = () => {
    if (members.length === 0 || amountPaise <= 0) return;
    const base = Math.floor(amountPaise / members.length);
    const rem = amountPaise % members.length;
    const next: Record<number, number> = {};
    const nextDraft: Record<number, string> = {};
    members.forEach((m, idx) => {
      const share = base + (idx < rem ? 1 : 0);
      next[m.userId] = share;
      nextDraft[m.userId] = (share / 100).toFixed(2);
    });
    setExactSplitsPaise(next);
    setExactDraftStrings(nextDraft);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setErrorMsg(null);
    if (amountPaise <= 0) {
      setErrorMsg("Enter a valid positive amount.");
      return;
    }
    if (splitType === "EQUAL" && selectedIds.length === 0) {
      setErrorMsg("Select at least one participant.");
      return;
    }
    if (splitType === "EXACT") {
      const sum = Object.values(exactSplitsPaise).reduce((acc, v) => acc + (v || 0), 0);
      if (sum !== amountPaise) {
        setErrorMsg("Exact split shares must sum exactly to the expense total.");
        return;
      }
    }

    await onSubmit({
      description: description.trim(),
      amountPaise,
      paidByUserId,
      splitType,
      category,
      notes: notes.trim() || undefined,
      participantUserIds: splitType === "EQUAL" ? selectedIds : undefined,
      exactSplitsPaise: splitType === "EXACT" ? exactSplitsPaise : undefined,
    });

    if (!initialExpense) {
      setDescription("");
      setAmountStr("");
      setNotes("");
      setExactSplitsPaise({});
      setExactDraftStrings({});
    }
  };

  return (
    <form onSubmit={handleSubmit} className="bg-card border border-line rounded-xl p-5 space-y-4">
      <div className="flex items-center justify-between">
        <h3 className="text-sm font-semibold text-ink">
          {initialExpense ? "Edit Expense" : "Add New Expense"}
        </h3>
        {initialExpense && onCancelEdit && (
          <button type="button" onClick={onCancelEdit} className="text-xs text-muted hover:text-ink">
            Cancel Edit
          </button>
        )}
      </div>

      {errorMsg && (
        <p role="alert" className="text-xs text-red-400 bg-red-950/30 border border-red-500/40 rounded-lg px-3 py-2">
          {errorMsg}
        </p>
      )}

      <div>
        <label htmlFor="exp-desc" className="block text-xs font-medium text-muted mb-1">
          Description
        </label>
        <input
          id="exp-desc"
          type="text"
          required
          value={description}
          onChange={(e) => setDescription(e.target.value)}
          placeholder="e.g. Mess Dinner, Grocery Run"
          className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
        />
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
        <div className="min-w-0 sm:col-span-2">
          <label htmlFor="exp-amount" className="block text-xs font-medium text-muted mb-1">
            Amount (₹)
          </label>
          <input
            id="exp-amount"
            type="number"
            step="0.01"
            min="0.01"
            required
            value={amountStr}
            onChange={(e) => setAmountStr(e.target.value)}
            placeholder="0.00"
            className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm font-mono text-ink"
          />
        </div>
        <div className="min-w-0">
          <label htmlFor="exp-payer" className="block text-xs font-medium text-muted mb-1">
            Paid By
          </label>
          <select
            id="exp-payer"
            value={paidByUserId}
            onChange={(e) => setPaidByUserId(Number(e.target.value))}
            className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
          >
            {members.map((m) => (
              <option key={m.userId} value={m.userId}>
                {m.name}
              </option>
            ))}
          </select>
        </div>
        <div className="min-w-0">
          <label htmlFor="exp-category" className="block text-xs font-medium text-muted mb-1">
            Category
          </label>
          <select
            id="exp-category"
            value={category}
            onChange={(e) => setCategory(e.target.value as ExpenseCategory)}
            className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
          >
            {CATEGORIES.map((c) => (
              <option key={c} value={c}>
                {c}
              </option>
            ))}
          </select>
        </div>
      </div>

      <div className="grid grid-cols-2 p-1 bg-surface border border-line rounded-lg">
        {(["EQUAL", "EXACT"] as SplitType[]).map((type) => (
          <button
            key={type}
            type="button"
            onClick={() => {
              setSplitType(type);
              setErrorMsg(null);
            }}
            className={`py-1.5 text-xs font-semibold rounded-md transition-colors ${
              splitType === type ? "bg-indigo-600 text-white" : "text-muted hover:text-ink"
            }`}
          >
            {type === "EQUAL" ? "Split Equally" : "Exact Amounts"}
          </button>
        ))}
      </div>

      <SplitCalculator
        members={members}
        splitType={splitType}
        amountPaise={amountPaise}
        selectedParticipantIds={selectedIds}
        onToggleParticipant={handleToggleParticipant}
        exactSplitsPaise={exactSplitsPaise}
        exactDraftStrings={exactDraftStrings}
        onChangeExact={(uid, raw) => {
          setExactDraftStrings((prev) => ({ ...prev, [uid]: raw }));
          const parsed = parseFloat(raw || "0");
          setExactSplitsPaise((prev) => ({
            ...prev,
            [uid]: Number.isFinite(parsed) && parsed >= 0 ? Math.round(parsed * 100) : 0,
          }));
        }}
        onDistributeEqually={handleDistributeEqually}
      />

      <input
        type="text"
        value={notes}
        onChange={(e) => setNotes(e.target.value)}
        placeholder="Notes (optional)"
        className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-xs text-ink"
      />

      <button
        type="submit"
        disabled={submitting || members.length === 0}
        className="w-full py-2.5 rounded-lg text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500 disabled:opacity-50"
      >
        {submitting ? "Saving..." : initialExpense ? "Save Changes" : "Record Expense"}
      </button>
    </form>
  );
}
