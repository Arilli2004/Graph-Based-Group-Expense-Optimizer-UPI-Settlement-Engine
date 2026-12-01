import { useEffect, useState } from "react";
import { useOutletContext, useParams } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Plus } from "lucide-react";
import type { AppOutletContext } from "../components/layout/AppShell";
import { expensesApi, groupsApi } from "../api/endpoints";
import { useToast } from "../context/ToastContext";
import type { ExpenseV2, GroupRole } from "../types/api";
import { GroupCard } from "../components/groups/GroupCard";
import { MemberList } from "../components/groups/MemberList";
import { GroupSettings } from "../components/groups/GroupSettings";
import { ExpenseForm } from "../components/expenses/ExpenseForm";
import { ExpenseTable } from "../components/expenses/ExpenseTable";
import { SpinnerBanner } from "../components/common/StateViews";

export function GroupsPage() {
  const { groups, activeGroupId, setActiveGroupId } = useOutletContext<AppOutletContext>();
  const { groupId } = useParams<{ groupId?: string }>();
  const queryClient = useQueryClient();
  const { pushToast } = useToast();

  useEffect(() => {
    if (!groupId) return;
    const parsed = Number(groupId);
    if (Number.isInteger(parsed) && parsed > 0 && parsed !== activeGroupId) {
      if (groups.some((g) => g.id === parsed)) {
        setActiveGroupId(parsed);
      }
    }
  }, [groupId, groups, activeGroupId, setActiveGroupId]);

  const [newGroupName, setNewGroupName] = useState("");
  const [newGroupDesc, setNewGroupDesc] = useState("");
  const [editingExpense, setEditingExpense] = useState<ExpenseV2 | null>(null);

  const activeGroup = groups.find((g) => g.id === activeGroupId) ?? null;

  const { data: expensePage, isLoading: loadingExpenses } = useQuery({
    queryKey: ["expenses", activeGroupId],
    queryFn: () => expensesApi.list(activeGroupId!, 0, 50),
    enabled: Boolean(activeGroupId),
  });

  const createGroupMutation = useMutation({
    mutationFn: groupsApi.create,
    onSuccess: (created) => {
      pushToast(`Created group "${created.groupName}".`);
      setNewGroupName("");
      setNewGroupDesc("");
      setActiveGroupId(created.id);
      void queryClient.invalidateQueries({ queryKey: ["groups"] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  const addMemberMutation = useMutation({
    mutationFn: (payload: { name: string; email?: string; upiId: string; role: GroupRole }) =>
      groupsApi.addMember(activeGroupId!, payload),
    onSuccess: () => {
      pushToast("Member added to group.");
      void queryClient.invalidateQueries({ queryKey: ["groups"] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  const updateRoleMutation = useMutation({
    mutationFn: ({ userId, role }: { userId: number; role: GroupRole }) =>
      groupsApi.updateRole(activeGroupId!, userId, role),
    onSuccess: () => {
      pushToast("Member role updated.");
      void queryClient.invalidateQueries({ queryKey: ["groups"] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  const saveExpenseMutation = useMutation({
    mutationFn: async (payload: Parameters<typeof expensesApi.create>[1]) => {
      if (editingExpense) {
        return expensesApi.update(activeGroupId!, editingExpense.id, payload);
      }
      return expensesApi.create(activeGroupId!, payload);
    },
    onSuccess: () => {
      pushToast(editingExpense ? "Expense updated." : "Expense recorded.");
      setEditingExpense(null);
      void queryClient.invalidateQueries({ queryKey: ["expenses", activeGroupId] });
      void queryClient.invalidateQueries({ queryKey: ["groups"] });
      void queryClient.invalidateQueries({ queryKey: ["optimization", activeGroupId] });
      void queryClient.invalidateQueries({ queryKey: ["analytics", activeGroupId] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  const cancelExpenseMutation = useMutation({
    mutationFn: (expenseId: number) => expensesApi.cancel(activeGroupId!, expenseId),
    onSuccess: () => {
      pushToast("Expense cancelled and balances recalculated.");
      void queryClient.invalidateQueries({ queryKey: ["expenses", activeGroupId] });
      void queryClient.invalidateQueries({ queryKey: ["groups"] });
      void queryClient.invalidateQueries({ queryKey: ["optimization", activeGroupId] });
    },
    onError: (err: Error) => pushToast(err.message, "error"),
  });

  const canManage = activeGroup?.currentUserRole === "OWNER" || activeGroup?.currentUserRole === "ADMIN";
  const canWrite = canManage || activeGroup?.currentUserRole === "MEMBER";

  return (
    <div className="space-y-6">
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (!newGroupName.trim()) return;
            createGroupMutation.mutate({ groupName: newGroupName.trim(), description: newGroupDesc.trim() || undefined });
          }}
          className="bg-card border border-line rounded-xl p-5 space-y-3"
        >
          <div className="flex items-center gap-2">
            <Plus className="w-4 h-4 text-indigo-400" />
            <h2 className="text-sm font-semibold text-ink">Create New Group</h2>
          </div>
          <input
            type="text"
            required
            value={newGroupName}
            onChange={(e) => setNewGroupName(e.target.value)}
            placeholder="Group name (e.g. Ladakh Trip 2026)"
            className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-sm text-ink"
          />
          <input
            type="text"
            value={newGroupDesc}
            onChange={(e) => setNewGroupDesc(e.target.value)}
            placeholder="Description (optional)"
            className="w-full rounded-lg bg-surface border border-line px-3 py-2 text-xs text-ink"
          />
          <button
            type="submit"
            disabled={createGroupMutation.isPending}
            className="w-full py-2 rounded-lg text-sm font-semibold bg-indigo-600 text-white hover:bg-indigo-500"
          >
            {createGroupMutation.isPending ? "Creating..." : "Create Group"}
          </button>
        </form>

        <div className="lg:col-span-2 grid grid-cols-1 sm:grid-cols-2 gap-4">
          {groups.map((g) => (
            <GroupCard
              key={g.id}
              group={g}
              isSelected={g.id === activeGroupId}
              onSelect={() => setActiveGroupId(g.id)}
            />
          ))}
        </div>
      </div>

      {activeGroup && (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-start">
          <div className="lg:col-span-5 space-y-6">
            {canWrite ? (
              <ExpenseForm
                members={activeGroup.members}
                initialExpense={editingExpense}
                submitting={saveExpenseMutation.isPending}
                onCancelEdit={() => setEditingExpense(null)}
                onSubmit={async (payload) => {
                  await saveExpenseMutation.mutateAsync(payload);
                }}
              />
            ) : (
              <div className="bg-card border border-line rounded-xl p-5 text-xs text-muted">
                You have VIEWER access in {activeGroup.groupName} and cannot create or edit expenses.
              </div>
            )}

            <MemberList
              members={activeGroup.members}
              canManage={canManage}
              onRoleChange={(userId, role) => updateRoleMutation.mutate({ userId, role })}
            />

            <GroupSettings
              canManage={canManage}
              submitting={addMemberMutation.isPending}
              onAddMember={async (payload) => {
                await addMemberMutation.mutateAsync(payload);
              }}
            />
          </div>

          <div className="lg:col-span-7">
            {loadingExpenses ? (
              <SpinnerBanner label="Loading group expenses..." />
            ) : (
              <ExpenseTable
                expenses={expensePage?.content ?? []}
                canWrite={canWrite}
                onEdit={setEditingExpense}
                onCancel={(id) => cancelExpenseMutation.mutate(id)}
              />
            )}
          </div>
        </div>
      )}
    </div>
  );
}
