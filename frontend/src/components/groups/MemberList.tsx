import type { GroupMemberDto, GroupRole } from "../../types/api";

interface MemberListProps {
  members: GroupMemberDto[];
  canManage: boolean;
  onRoleChange: (userId: number, role: GroupRole) => void;
}

export function MemberList({ members, canManage, onRoleChange }: MemberListProps) {
  return (
    <div className="bg-card border border-line rounded-xl overflow-hidden">
      <div className="px-5 py-4 border-b border-line flex items-center justify-between">
        <h3 className="text-sm font-semibold text-ink">Members &amp; Permissions</h3>
        <span className="text-xs font-mono text-muted">{members.length} total</span>
      </div>
      <ul className="divide-y divide-line">
        {members.map((m) => (
          <li key={m.userId} className="px-5 py-3 flex items-center justify-between gap-3">
            <div className="min-w-0">
              <p className="text-sm font-medium text-ink truncate">{m.name}</p>
              <p className="text-xs font-mono text-muted truncate">{m.upiId}</p>
            </div>
            {canManage && m.role !== "OWNER" ? (
              <select
                aria-label={`Role for ${m.name}`}
                value={m.role}
                onChange={(e) => onRoleChange(m.userId, e.target.value as GroupRole)}
                className="bg-surface border border-line rounded-lg px-2 py-1 text-xs font-mono text-ink"
              >
                <option value="ADMIN">ADMIN</option>
                <option value="MEMBER">MEMBER</option>
                <option value="VIEWER">VIEWER</option>
              </select>
            ) : (
              <span className="text-xs font-mono px-2.5 py-1 rounded bg-surface border border-line text-indigo-400">
                {m.role}
              </span>
            )}
          </li>
        ))}
      </ul>
    </div>
  );
}
