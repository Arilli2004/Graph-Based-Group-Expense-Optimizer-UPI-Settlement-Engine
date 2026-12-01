# SplitGraph V2 — Audited System Architecture

## 1. High-Level Topology

```text
React 18 + TypeScript + Vite SPA (frontend/, served via Nginx on :80)
   │  REST (/api/v2/**, legacy V1 /api/groups/**) + STOMP WebSocket (/ws)
   ▼
Spring Boot 3.5 Backend (Java 17+, :8080)
   ├── Security Layer: Stateless JWT + JTI Revocation (Redis + in-memory fallback),
   │   Refresh Token Rotation, Group RBAC (OWNER/ADMIN/MEMBER/VIEWER), RateLimitingFilter,
   │   STOMP CONNECT/SUBSCRIBE Membership Enforcement
   ├── Financial & DSA Engine: Integer-Paise (long / BIGINT), 3-Color DFS Cycle Detector,
   │   Dual Max-Heap Greedy O(N log N), Exact Backtracking (M <= 18), Bitmask DP O(3^M) (M <= 16),
   │   What-If Non-Mutating Simulator
   ├── Settlement & UPI Lifecycle: PENDING -> INITIATED -> PAYMENT_REPORTED -> CONFIRMED / DISPUTED / FAILED
   │   (with Idempotency Keys, Duplicate UTR Fraud Detection, Receiver-Only Confirmation, PDF Receipts)
   ├── Governance & Analytics: REQUIRES_NEW Audit Logs & Fraud Risk Scoring, CSV/PDF Exports
   ├── Persistence: Flyway (V1 baseline -> non-destructive V2 upgrade) on PostgreSQL 16 / H2
   └── AI Gateway ──▶ FastAPI Microservice (ai-service/, :8000)
                        ├── Receipt OCR: PaddleOCR (lazy background warmup) + Tesseract fallback
                        └── Financial Assistant: Verified Server-Side Tool Context + Optional LLM
```

## 2. Financial & Integer-Paise Invariants

1. **Zero Floating-Point Drift**: All monetary storage (`expenses.amount_paise`, `expense_splits.owed_paise`, `settlements.amount_paise`, `receipts.*_paise`, `receipt_items.*_paise`) and arithmetic run in integer `long` / PostgreSQL `BIGINT` paise (`1 INR = 100 paise`).
2. **Split Conservation**:
   - `EQUAL` splits distribute `amountPaise / N` with exact remainder `amountPaise % N` distributed `+1 paise` across the first `R` participants so $\sum \text{splits} = \text{amountPaise}$.
   - `EXACT` splits reject mismatched totals before persistence.
3. **Zero-Sum Ledger**: Across all `ACTIVE` group expenses and `CONFIRMED` settlements, $\sum_{u \in G} \text{netBalance}(u) = 0$ holds strictly before and after every optimization plan and confirmed payment.
4. **Over-Transfer Prevention**: Every simplified transfer edge $(u \to v, a)$ satisfies $a = \min(|\text{netBalance}(u)|, \text{netBalance}(v))$ without flipping creditor/debtor signs.
5. **Plan Superseding**: Persisting a new optimization plan transitions open `PENDING`/`INITIATED` settlements in that group to `FAILED` (`Superseded by newly generated settlement plan`), preventing duplicate open liabilities while preserving confirmed settlement history.

## 3. Security & Authorization Controls

- **JWT & Immediate Revocation**: Access tokens carry a `jti` UUID claim (`TokenRevocationService`), checked on every HTTP request (`JwtAuthenticationFilter`) and STOMP `CONNECT` (`WebSocketConfig`). `/api/v2/auth/logout` revokes both refresh tokens and active access-token `jti`s immediately.
- **Role-Based Access Control (RBAC)**:
  - `VIEWER`: read-only group data, graph optimization views, analytics, exports.
  - `MEMBER`: create/edit/cancel expenses, initiate/report own settlements, scan receipts, query AI assistant.
  - `ADMIN` / `OWNER`: manage members/roles, persist optimization plans, review fraud alerts.
  - **Self-Confirmation Blocked**: Settlement confirmation (`POST /api/v2/settlements/{id}/confirm`) strictly enforces non-payer receiver confirmation (unless `PlatformRole.ADMIN`).
- **Transaction Isolation for Security Telemetry**: `AuditLogService.log` and `FraudDetectionService.evaluateDuplicatePaymentReference` execute in `Propagation.REQUIRES_NEW` transactions so security rejections (`403` unauthorized access, `409` duplicate UTR) persist even when the outer business request rolls back.
- **Upload Validation**: `/api/v2/ai/receipts/scan` validates both MIME type and binary magic signatures (`PNG`, `JPEG`, `WEBP`, `PDF`) plus size limits (`<= 10 MB`), sanitizes internal error strings, and computes SHA-256 hashes to flag duplicate receipts.

## 4. Database & Flyway Migration Strategy

- `spring.flyway.baseline-on-migrate=true` with `baseline-version=1` enables seamless in-place upgrades of existing V1 databases alongside clean V1→V2 initialization.
- `V1__v1_baseline_schema.sql` establishes V1 tables (`users`, `expense_groups`, `group_members`, `expenses`, `expense_splits`).
- `V2__v2_enterprise_schema.sql` alters V1 tables non-destructively, backfills `amount_paise` and `owed_paise` from legacy float columns, adds unique/performance indexes, and creates V2 ledger, settlement, receipt, audit, fraud, notification, and AI tables (`25` foreign keys, `17` primary keys, `2` table unique constraints, `43` indexes verified on PostgreSQL 16).
