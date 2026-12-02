import { apiRequest } from "./client";
import type {
  AssistantChatResponse,
  AuditLog,
  AuthResponse,
  ExpenseCategory,
  ExpenseV2,
  FraudEvent,
  FraudEventStatus,
  GroupDetail,
  GroupRole,
  NotificationItem,
  OptimizationPlan,
  OverviewAnalytics,
  PageResponse,
  ReceiptScan,
  SettlementDetail,
  SettlementStrategyType,
  SimulationResponse,
  SplitType,
  UserProfile,
} from "../types/api";

export const authApi = {
  register: (body: { name: string; email: string; upiId: string; password: string }) =>
    apiRequest<AuthResponse>("/api/v2/auth/register", { method: "POST", body: JSON.stringify(body) }, false),
  login: (body: { email: string; password: string }) =>
    apiRequest<AuthResponse>("/api/v2/auth/login", { method: "POST", body: JSON.stringify(body) }, false),
  logout: (refreshToken?: string) =>
    apiRequest<void>("/api/v2/auth/logout", {
      method: "POST",
      body: JSON.stringify({ refreshToken: refreshToken ?? null }),
    }),
  me: () => apiRequest<UserProfile>("/api/v2/auth/me"),
  updateProfile: (body: { name: string; upiId: string }) =>
    apiRequest<UserProfile>("/api/v2/auth/me", { method: "PATCH", body: JSON.stringify(body) }),
  changePassword: (body: { currentPassword: string; newPassword: string }) =>
    apiRequest<void>("/api/v2/auth/me/password", { method: "POST", body: JSON.stringify(body) }),
};

export const groupsApi = {
  list: () => apiRequest<GroupDetail[]>("/api/v2/groups"),
  get: (id: number) => apiRequest<GroupDetail>(`/api/v2/groups/${id}`),
  create: (body: { groupName: string; description?: string }) =>
    apiRequest<GroupDetail>("/api/v2/groups", { method: "POST", body: JSON.stringify(body) }),
  addMember: (id: number, body: { name: string; email?: string; upiId: string; role?: GroupRole }) =>
    apiRequest<GroupDetail>(`/api/v2/groups/${id}/members`, { method: "POST", body: JSON.stringify(body) }),
  updateRole: (groupId: number, userId: number, role: GroupRole) =>
    apiRequest<GroupDetail>(`/api/v2/groups/${groupId}/members/${userId}/role`, {
      method: "PATCH",
      body: JSON.stringify({ role }),
    }),
};

export const expensesApi = {
  list: (groupId: number, page = 0, size = 25) =>
    apiRequest<PageResponse<ExpenseV2>>(`/api/v2/groups/${groupId}/expenses?page=${page}&size=${size}`),
  create: (
    groupId: number,
    body: {
      description: string;
      amountPaise: number;
      paidByUserId: number;
      splitType: SplitType;
      category?: ExpenseCategory;
      notes?: string;
      participantUserIds?: number[];
      exactSplitsPaise?: Record<number, number>;
    }
  ) =>
    apiRequest<ExpenseV2>(`/api/v2/groups/${groupId}/expenses`, {
      method: "POST",
      body: JSON.stringify(body),
    }),
  update: (
    groupId: number,
    expenseId: number,
    body: {
      description: string;
      amountPaise: number;
      paidByUserId: number;
      splitType: SplitType;
      category?: ExpenseCategory;
      notes?: string;
      participantUserIds?: number[];
      exactSplitsPaise?: Record<number, number>;
    }
  ) =>
    apiRequest<ExpenseV2>(`/api/v2/groups/${groupId}/expenses/${expenseId}`, {
      method: "PATCH",
      body: JSON.stringify(body),
    }),
  cancel: (groupId: number, expenseId: number) =>
    apiRequest<ExpenseV2>(`/api/v2/groups/${groupId}/expenses/${expenseId}/cancel`, {
      method: "POST",
    }),
};

export const optimizationApi = {
  getGraph: (groupId: number, strategy: SettlementStrategyType = "GREEDY") =>
    apiRequest<OptimizationPlan>(`/api/v2/groups/${groupId}/optimization/graph?strategy=${strategy}`),
  run: (groupId: number, strategy: SettlementStrategyType, persistPlan = true) =>
    apiRequest<OptimizationPlan>(`/api/v2/groups/${groupId}/optimization/run`, {
      method: "POST",
      body: JSON.stringify({ strategy, persistPlan, includeBenchmarks: true }),
    }),
  plans: (groupId: number) => apiRequest<OptimizationPlan[]>(`/api/v2/groups/${groupId}/optimization/plans`),
  simulate: (
    groupId: number,
    body: {
      strategy: SettlementStrategyType;
      addedMembers?: Array<{ name: string; upiId: string }>;
      removedMemberIds?: number[];
      addedExpenses?: Array<{
        description: string;
        amountPaise: number;
        paidByUserId: number;
        splitType: SplitType;
        participantUserIds?: number[];
      }>;
      removedExpenseIds?: number[];
      modifiedExpenses?: Array<{ expenseId: number; newAmountPaise: number }>;
      simulatedPayments?: Array<{ fromUserId: number; toUserId: number; amountPaise: number }>;
    }
  ) =>
    apiRequest<SimulationResponse>(`/api/v2/groups/${groupId}/optimization/simulate`, {
      method: "POST",
      body: JSON.stringify(body),
    }),
};

export const settlementsApi = {
  list: (groupId?: number) =>
    apiRequest<SettlementDetail[]>(groupId ? `/api/v2/settlements?groupId=${groupId}` : "/api/v2/settlements"),
  initiate: (id: number, idempotencyKey: string) =>
    apiRequest<SettlementDetail>(`/api/v2/settlements/${id}/initiate`, {
      method: "POST",
      body: JSON.stringify({ idempotencyKey }),
    }),
  report: (id: number, body: { paymentReference: string; idempotencyKey: string; notes?: string }) =>
    apiRequest<SettlementDetail>(`/api/v2/settlements/${id}/report`, {
      method: "POST",
      body: JSON.stringify(body),
    }),
  confirm: (id: number, body: { idempotencyKey: string; notes?: string }) =>
    apiRequest<SettlementDetail>(`/api/v2/settlements/${id}/confirm`, {
      method: "POST",
      body: JSON.stringify(body),
    }),
  dispute: (id: number, body: { reason: string; idempotencyKey: string }) =>
    apiRequest<SettlementDetail>(`/api/v2/settlements/${id}/dispute`, {
      method: "POST",
      body: JSON.stringify(body),
    }),
};

export const analyticsApi = {
  overview: (groupId: number, from?: string, to?: string) => {
    const params = new URLSearchParams();
    if (from) params.set("from", new Date(from).toISOString());
    if (to) params.set("to", new Date(to + "T23:59:59Z").toISOString());
    const qs = params.toString();
    return apiRequest<OverviewAnalytics>(`/api/v2/analytics/groups/${groupId}/overview${qs ? `?${qs}` : ""}`);
  },
};

export const aiApi = {
  scanReceipt: (groupId: number, file: File) => {
    const form = new FormData();
    form.append("file", file);
    return apiRequest<ReceiptScan>(`/api/v2/ai/receipts/scan?groupId=${groupId}`, {
      method: "POST",
      body: form,
    });
  },
  listGroupReceipts: (groupId: number) => apiRequest<ReceiptScan[]>(`/api/v2/ai/groups/${groupId}/receipts`),
  approveReceipt: (
    receiptId: number,
    body: {
      description: string;
      amountPaise: number;
      paidByUserId: number;
      splitType: SplitType;
      category?: ExpenseCategory;
      participantUserIds?: number[];
    }
  ) =>
    apiRequest<ExpenseV2>(`/api/v2/ai/receipts/${receiptId}/approve`, {
      method: "POST",
      body: JSON.stringify(body),
    }),
  chat: (body: { groupId: number; conversationId?: number; question: string }) =>
    apiRequest<AssistantChatResponse>("/api/v2/ai/assistant/chat", {
      method: "POST",
      body: JSON.stringify(body),
    }),
};

export const governanceApi = {
  groupFraud: (groupId: number) => apiRequest<FraudEvent[]>(`/api/v2/fraud/groups/${groupId}`),
  allFraud: () => apiRequest<FraudEvent[]>("/api/v2/fraud/events"),
  reviewFraud: (eventId: number, status: FraudEventStatus, resolutionNotes?: string) =>
    apiRequest<FraudEvent>(`/api/v2/fraud/events/${eventId}/review`, {
      method: "PATCH",
      body: JSON.stringify({ status, resolutionNotes }),
    }),
  auditLogs: (groupId: number, page = 0) =>
    apiRequest<PageResponse<AuditLog>>(`/api/v2/audit/groups/${groupId}?page=${page}&size=25`),
  notifications: () => apiRequest<NotificationItem[]>("/api/v2/notifications"),
  markRead: (id: number) => apiRequest<void>(`/api/v2/notifications/${id}/read`, { method: "PATCH" }),
};
