import { useState } from "react";
import type { GroupRole } from "../../types/api";

export function GroupSettings({
  canManage,
  onAddMember,
  submitting,
}: {
  canManage: boolean;
  onAddMember: (payload: { name: string; email?: string; upiId: string; role: GroupRole }) => Promise<void>;
  submitting: boolean;
}) {
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [upiId, setUpiId] = useState("");
  const [role, setRole] = useState<GroupRole>("MEMBER");

  if (!canManage) {
    return (
      <div className="bg-card border border-line rounded-xl p-5 text-xs text-muted">
        Only group OWNER or ADMIN members can enroll new participants or modify member roles.
      </div>
    );
  }

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    await onAddMember({
      name,
      email: email.trim() || undefined,
      upiId,
      role,
    });
    setName("");
    setEmail("");
    setUpiId("");
    setRole("MEMBER");
  };

  return (
    <form onSubmit={handleSubmit} className="bg-card border border-line rounded-xl p-5 space-y-3">
      <h3 className="text-sm font-semibold text-ink">Enroll Group Member</h3>
      <input
        type="text"
        required
        value={name}
        onChange={(e) => setName(e.target.value)}
        placeholder="Full name"
        className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
      />
      <input
        type="text"
        required
        value={upiId}
        onChange={(e) => setUpiId(e.target.value)}
        placeholder="UPI ID (e.g. priya@okaxis)"
        className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm font-mono text-ink"
      />
      <input
        type="email"
        value={email}
        onChange={(e) => setEmail(e.target.value)}
        placeholder="Email (optional)"
        className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
      />
      <select
        aria-label="Member role"
        value={role}
        onChange={(e) => setRole(e.target.value as GroupRole)}
        className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
      >
        <option value="MEMBER">MEMBER (Add &amp; settle expenses)</option>
        <option value="ADMIN">ADMIN (Manage group &amp; members)</option>
        <option value="VIEWER">VIEWER (Read-only)</option>
      </select>
      <button
        type="submit"
        disabled={submitting}
        className="w-full py-2 rounded-lg text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500 disabled:opacity-50"
      >
        {submitting ? "Adding..." : "Add Member"}
      </button>
    </form>
  );
}
