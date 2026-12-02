export type PlatformRole = "USER" | "ADMIN";
export type GroupRole = "OWNER" | "ADMIN" | "MEMBER" | "VIEWER";
export type SplitType = "EQUAL" | "EXACT";
export type ExpenseCategory =
  | "GENERAL"
  | "FOOD"
  | "UTILITIES"
  | "GROCERIES"
  | "TRANSPORT"
  | "ENTERTAINMENT"
  | "RENT"
  | "SHOPPING"
  | "TRAVEL"
  | "HEALTH";
export type ExpenseStatus = "ACTIVE" | "CANCELLED";
export type SettlementStrategyType = "GREEDY" | "EXACT" | "BITMASK";
export type PaymentStatus =
  | "PENDING"
  | "INITIATED"
  | "PAYMENT_REPORTED"
  | "CONFIRMED"
  | "DISPUTED"
  | "FAILED";
export type RiskLevel = "LOW_RISK" | "MEDIUM_RISK" | "HIGH_RISK";
export type FraudEventStatus = "OPEN" | "REVIEWED" | "DISMISSED" | "CONFIRMED_ISSUE";
export type ReceiptStatus = "SCANNED" | "APPROVED" | "REJECTED" | "FAILED";

export interface UserDto {
  id: number;
  name: string;
  email: string | null;
  upiId: string;
}

export interface UserProfile {
  id: number;
  name: string;
  email: string;
  upiId: string;
  platformRole: PlatformRole;
  active: boolean;
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresInSeconds: number;
  user: UserProfile;
}

export interface GroupMemberDto {
  userId: number;
  name: string;
  email: string | null;
  upiId: string;
  role: GroupRole;
  joinedAt: string;
}

export interface GroupDetail {
  id: number;
  groupName: string;
  description: string | null;
  currency: string;
  currentUserRole: GroupRole;
  totalSpendPaise: number;
  totalSpendRupees: number;
  expenseCount: number;
  pendingSettlementCount: number;
  members: GroupMemberDto[];
  createdAt: string;
  updatedAt: string;
}

export interface ExpenseSplitV2 {
  user: UserDto;
  owedPaise: number;
  owedRupees: number;
}

export interface ExpenseV2 {
  id: number;
  groupId: number;
  description: string;
  amountPaise: number;
  amountRupees: number;
  paidBy: UserDto;
  splitType: SplitType;
  category: ExpenseCategory;
  status: ExpenseStatus;
  notes: string | null;
  receiptId: number | null;
  splits: ExpenseSplitV2[];
  createdAt: string;
  updatedAt: string;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface GraphEdgeV2 {
  from: UserDto;
  to: UserDto;
  amountPaise: number;
  amountRupees: number;
}

export interface DebtCycleDto {
  cycleNodeIds: number[];
  cycleNodeNames: string[];
  cyclePath: string;
  bottleneckAmount: number;
}

export interface BalanceV2 {
  user: UserDto;
  netBalancePaise: number;
  netBalanceRupees: number;
  status: "CREDITOR" | "DEBTOR" | "SETTLED";
}

export interface SettlementItemV2 {
  settlementId: number | null;
  from: UserDto;
  to: UserDto;
  amountPaise: number;
  amountRupees: number;
  status: PaymentStatus;
  upiLink: string;
  paymentReference: string | null;
}

export interface AlgorithmStep {
  stepNumber: number;
  phase:
    | "GRAPH_CONSTRUCTION"
    | "BALANCE_CALCULATION"
    | "CREDITOR_SELECTION"
    | "DEBTOR_SELECTION"
    | "TRANSFER_CALCULATION"
    | "BALANCE_UPDATE"
    | "FINAL_SETTLEMENT";
  title: string;
  description: string;
  actorFromId: number | null;
  actorFromName: string | null;
  actorToId: number | null;
  actorToName: string | null;
  amountPaise: number | null;
}

export interface StrategyBenchmark {
  strategy: SettlementStrategyType;
  supported: boolean;
  exactOptimal: boolean;
  transactionCount: number;
  iterations: number;
  inputNodeCount: number;
  executionTimeNanos: number;
  executionTimeMs: number;
  note: string;
}

export interface OptimizationPlan {
  planId: number | null;
  groupId: number;
  groupName: string;
  strategy: SettlementStrategyType;
  exactOptimal: boolean;
  executionTimeNanos: number;
  executionTimeMs: number;
  iterations: number;
  rawEdgeCount: number;
  minimizedCount: number;
  transactionsSaved: number;
  totalVolumePaise: number;
  totalVolumeRupees: number;
  rawDebtEdges: GraphEdgeV2[];
  detectedCycles: DebtCycleDto[];
  netBalances: BalanceV2[];
  settlements: SettlementItemV2[];
  executionSteps: AlgorithmStep[];
  benchmarks: StrategyBenchmark[];
  createdAt: string;
}

export interface PaymentHistoryItem {
  id: number;
  submittedById: number;
  submittedByName: string;
  amountPaise: number;
  status: PaymentStatus;
  upiReferenceId: string | null;
  idempotencyKey: string;
  notes: string | null;
  createdAt: string;
}

export interface SettlementDetail {
  id: number;
  planId: number;
  groupId: number;
  groupName: string;
  payer: UserDto;
  receiver: UserDto;
  amountPaise: number;
  amountRupees: number;
  status: PaymentStatus;
  upiDeepLink: string;
  paymentReference: string | null;
  disputeReason: string | null;
  initiatedAt: string | null;
  reportedAt: string | null;
  confirmedAt: string | null;
  paymentHistory: PaymentHistoryItem[];
  createdAt: string;
}

export interface OverviewAnalytics {
  groupId: number;
  groupName: string;
  totalSpendPaise: number;
  totalSpendRupees: number;
  expenseCount: number;
  averagePerMemberPaise: number;
  averagePerExpensePaise: number;
  topCategory: string;
  highestSpenderName: string;
  highestSpenderPaise: number;
  totalSettlementCount: number;
  confirmedSettlementCount: number;
  settlementCompletionRatePercent: number;
  memberContributions: Array<{
    userId: number;
    name: string;
    paidPaise: number;
    sharePaise: number;
    netBalancePaise: number;
  }>;
  categoryBreakdown: Array<{
    category: ExpenseCategory;
    totalPaise: number;
    totalRupees: number;
    sharePercent: number;
    expenseCount: number;
  }>;
  monthlyTrends: Array<{
    month: string;
    totalPaise: number;
    totalRupees: number;
    expenseCount: number;
  }>;
  weeklyTrends: Array<{
    weekLabel: string;
    totalPaise: number;
    totalRupees: number;
    expenseCount: number;
  }>;
}

export interface SimulationResponse {
  groupId: number;
  strategy: SettlementStrategyType;
  baseline: SimulationSnapshot;
  simulated: SimulationSnapshot;
  transferDelta: number;
  volumeDeltaPaise: number;
}

export interface SimulationSnapshot {
  rawEdgeCount: number;
  minimizedTransferCount: number;
  cycleCount: number;
  totalVolumePaise: number;
  balances: Array<{ user: UserDto; netBalancePaise: number; netBalanceRupees: number }>;
  transfers: Array<{
    from: UserDto;
    to: UserDto;
    amountPaise: number;
    amountRupees: number;
    upiLink: string;
  }>;
  benchmarks: StrategyBenchmark[];
}

export interface ReceiptScan {
  id: number;
  groupId: number;
  uploadedById: number;
  originalFilename: string;
  merchantName: string | null;
  purchaseDate: string | null;
  subtotalPaise: number | null;
  taxPaise: number | null;
  totalPaise: number | null;
  ocrConfidence: number | null;
  status: ReceiptStatus;
  validationWarnings: string[];
  items: Array<{
    id: number;
    itemName: string;
    quantity: number;
    unitPricePaise: number;
    lineTotalPaise: number;
  }>;
  approvedExpenseId: number | null;
  createdAt: string;
}

export interface AssistantChatResponse {
  conversationId: number;
  groupId: number;
  answer: string;
  toolsUsed: string[];
  verifiedData: Record<string, unknown>;
  providerMode: string;
  history: Array<{
    id: number;
    role: string;
    content: string;
    structuredDataJson: string | null;
    toolsUsed: string | null;
    createdAt: string;
  }>;
}

export interface FraudEvent {
  id: number;
  groupId: number | null;
  actorId: number | null;
  eventType: string;
  riskScore: number;
  riskLevel: RiskLevel;
  status: FraudEventStatus;
  title: string;
  description: string;
  entityType: string | null;
  entityId: number | null;
  signals: string[];
  reviewedById: number | null;
  resolutionNotes: string | null;
  createdAt: string;
  reviewedAt: string | null;
}

export interface AuditLog {
  id: number;
  actorId: number | null;
  actorEmail: string | null;
  groupId: number | null;
  action: string;
  entityType: string;
  entityId: string | null;
  summary: string;
  ipAddress: string | null;
  createdAt: string;
}

export interface NotificationItem {
  id: number;
  userId: number;
  groupId: number | null;
  eventType: string;
  title: string;
  message: string;
  read: boolean;
  payloadJson: string | null;
  createdAt: string;
}
