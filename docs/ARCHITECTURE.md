# SplitGraph V2 — Audited System Architecture, ER Schema, API & Security Reference

## 1. High-Level Component Topology

```text
React 18 + TypeScript + Vite SPA (frontend/, Nginx on :80 / host :3000 or FRONTEND_PORT)
   │  REST (/api/v2/**, legacy V1 /api/groups/**) + STOMP WebSocket (/ws)
   ▼
Spring Boot 3.5 Backend (Java 17+, :8080)
   ├── Security Layer: Stateless JWT + JTI Revocation (Redis + bounded in-memory fallback),
   │   Refresh Token Rotation + Replay Theft Revocation (noRollbackFor UnauthorizedException),
   │   Group RBAC (OWNER/ADMIN/MEMBER/VIEWER), RateLimitingFilter, STOMP Auth/Topic Check
   ├── Financial & DSA Engine: Integer-Paise (long / BIGINT), 3-Color DFS Cycle Detector,
   │   Dual Max-Heap Greedy O(N log N), Exact Backtracking (M <= 18, 500k state budget),
   │   Bitmask DP O(3^M) (M <= 16), Automatic GREEDY Fallback for Large/Dense Graphs
   ├── Settlement & UPI Lifecycle: PESSIMISTIC_WRITE Row Locks, Idempotency Keys,
   │   Duplicate UTR Detection, Receiver-Only Confirmation, OpenPDF Receipt Generation
   ├── Governance & Analytics: REQUIRES_NEW Immutable Audit Logs & Fraud Scoring, CSV/PDF Exports
   ├── Persistence: Flyway (V1 baseline + non-destructive V2 upgrade) on PostgreSQL 16 / H2
   └── AI Gateway ──▶ FastAPI Microservice (ai-service/, :8000)
                        ├── Receipt OCR: PaddleOCR (background warmup) + Tesseract fallback
                        └── Financial Assistant: Server-Computed Tool Context + Optional OpenAI-Compatible LLM
```

---

## 2. Database Entity-Relationship Diagram (V1 + V2 Schema)

Verified on PostgreSQL 16 via Flyway (`V1__v1_baseline_schema.sql` + `V2__v2_enterprise_schema.sql`): `17` relations (`16` application tables + `flyway_schema_history`), `25` foreign keys, `17` primary keys, `2` table unique constraints, and `43` indexes.

```mermaid
erDiagram
    users ||--o{ group_members : "joins"
    expense_groups ||--o{ group_members : "contains"
    users ||--o{ expenses : "pays"
    expense_groups ||--o{ expenses : "tracks"
    expenses ||--o{ expense_splits : "divides_into"
    users ||--o{ expense_splits : "owes"
    users ||--o{ refresh_tokens : "owns"
    expense_groups ||--o{ settlement_plans : "generates"
    settlement_plans ||--o{ settlements : "contains"
    expense_groups ||--o{ settlements : "settles"
    users ||--o{ settlements : "payer_or_receiver"
    settlements ||--o{ payments : "logs_attempts"
    expense_groups ||--o{ receipts : "stores"
    receipts ||--o{ receipt_items : "parses"
    expense_groups ||--o{ ai_conversations : "hosts"
    ai_conversations ||--o{ ai_messages : "contains"
    expense_groups ||--o{ fraud_events : "flags"
    expense_groups ||--o{ notifications : "notifies"
    expense_groups ||--o{ audit_logs : "audits"

    users {
        bigint id PK
        varchar name
        varchar email UK
        varchar upi_id UK
        varchar password_hash
        varchar platform_role
        boolean active
    }
    expense_groups {
        bigint id PK
        varchar group_name
        varchar description
        varchar currency
        bigint created_by_id FK
    }
    group_members {
        bigint group_id PK,FK
        bigint user_id PK,FK
        varchar role
    }
    expenses {
        bigint id PK
        bigint group_id FK
        bigint paid_by_id FK
        varchar description
        bigint amount_paise
        varchar split_type
        varchar category
        varchar status
    }
    expense_splits {
        bigint expense_id PK,FK
        bigint user_id PK,FK
        bigint owed_paise
    }
    settlement_plans {
        bigint id PK
        bigint group_id FK
        varchar strategy
        boolean exact_optimal
        int raw_edge_count
        int minimized_count
        bigint total_volume_paise
    }
    settlements {
        bigint id PK
        bigint plan_id FK
        bigint group_id FK
        bigint payer_id FK
        bigint receiver_id FK
        bigint amount_paise
        varchar status
        varchar payment_reference
    }
    payments {
        bigint id PK
        bigint settlement_id FK
        bigint submitted_by_id FK
        bigint amount_paise
        varchar status
        varchar upi_reference_id
        varchar idempotency_key UK
    }
    receipts {
        bigint id PK
        bigint group_id FK
        bigint uploaded_by_id FK
        varchar sha256_hash
        bigint total_paise
        varchar status
        bigint approved_expense_id
    }
```

---

## 3. REST & WebSocket API Reference

OpenAPI / Swagger UI is served at `/swagger-ui.html` (`/v3/api-docs`). All `/api/v2/**` endpoints (except `/api/v2/auth/register`, `/login`, `/refresh`) require `Authorization: Bearer <jwt>`.

- **Auth (`/api/v2/auth`)**:
  - `POST /register`, `POST /login`, `POST /refresh`, `POST /logout`
  - `GET /me`, `PATCH /me`, `POST /me/password`
- **Groups & Expenses (`/api/v2/groups`)**:
  - `GET /`, `POST /`, `GET /{groupId}`, `POST /{groupId}/members`, `PATCH /{groupId}/members/{userId}/role`
  - `GET /{groupId}/expenses?page=&size=`, `POST /{groupId}/expenses`, `PATCH /{groupId}/expenses/{expenseId}`, `POST /{groupId}/expenses/{expenseId}/cancel`
- **Optimization & What-If Simulator (`/api/v2/groups/{groupId}/optimization`)**:
  - `GET /graph?strategy=GREEDY|EXACT|BITMASK`
  - `POST /run` (`strategy`, `persistPlan`, `includeBenchmarks`)
  - `GET /plans`, `GET /cycles`, `POST /simulate` (non-mutating hypothetical deltas)
- **Settlements & UPI Lifecycle (`/api/v2/settlements`)**:
  - `GET /?groupId=`, `GET /{id}`
  - `POST /{id}/initiate`, `POST /{id}/report` (requires `paymentReference` + `idempotencyKey`), `POST /{id}/confirm` (receiver-only), `POST /{id}/dispute`
  - `GET /{id}/receipt` (PDF receipt download)
- **Analytics (`/api/v2/analytics/groups/{groupId}`)**:
  - `GET /overview`, `GET /monthly`, `GET /categories`, `GET /export/csv`, `GET /export/pdf`
- **AI OCR & Assistant (`/api/v2/ai`)**:
  - `POST /receipts/scan?groupId=` (`multipart/form-data`), `GET /groups/{groupId}/receipts`, `GET /receipts/{id}`, `POST /receipts/{id}/approve`
  - `POST /assistant/chat`
- **Governance & Notifications**:
  - `GET /api/v2/fraud/groups/{groupId}`, `GET /api/v2/fraud/events`, `PATCH /api/v2/fraud/events/{eventId}/review`
  - `GET /api/v2/audit/groups/{groupId}?page=&size=`
  - `GET /api/v2/notifications`, `PATCH /api/v2/notifications/{id}/read`
- **Legacy V1 (`/api/groups/**`)**: Preserved cleanly for backward compatibility.
- **Real-Time STOMP (`/ws`)**: `CONNECT` validates JWT (`Authorization` header, `jti` revocation check) and `SUBSCRIBE /topic/groups/{groupId}` enforces group membership.

---

## 4. Financial Invariants, DSA Complexity & Measured Benchmarks

1. **Zero Floating-Point Drift**: All monetary columns (`amount_paise`, `owed_paise`, `total_volume_paise`) use exact integer `long` / `BIGINT` (`1 INR = 100 paise`).
2. **Zero-Sum & Remainder Conservation**: `EQUAL` splits distribute `amountPaise % N` remainder `+1 paise` across the first `R` participants; every group graph satisfies $\sum_{u} \text{netBalance}(u) = 0$ before and after settlements.
3. **Strategy Bounds & Fallback**:
   - `GREEDY`: Dual `PriorityQueue` max-heaps in $O(N \log N)$ time.
   - `EXACT`: Zero-sum pair cancellation + branch-and-bound backtracking, bounded to $M \le 18$ non-zero users and `MAX_SEARCH_STATES = 500_000`.
   - `BITMASK`: Exact zero-sum subset-partition DP in $O(3^M)$, bounded to $M \le 16$ non-zero users.
   - `CycleDetector`: 3-color DFS recursion stack in $O(V + E)$.
   - When `EXACT` or `BITMASK` exceeds member limits or state budgets on large/dense groups, `DebtSimplifierEngine.optimizeV2` automatically falls back to `GREEDY`.

**Measured JUnit/Spring Boot Benchmarks (`SplitGraphV2DsaTest` & `SplitGraphV2IntegrationTest` on H2):**
- `10` members / `40` expenses: `3.125 ms` (Greedy), exact via `EXACT` / `BITMASK`.
- `16` members / `64` expenses: `2.363 ms` (Greedy), `EXACT` routed via budget fallback to `GREEDY`, `BITMASK` solved exact.
- `18` members / `72` expenses: `2.088 ms` (Greedy), `EXACT` / `BITMASK` automatically fell back to `GREEDY`.
- `25` members / `100` expenses: `2.340 ms` (Greedy), automatic fallback to `GREEDY`.
- `100` members / `400` expenses: `12.849 ms` (Greedy), automatic fallback to `GREEDY`.
- `6` concurrent expense `POST` requests (`CountDownLatch`): `197.49 ms` total with `0` failures.
- `4` concurrent settlement confirmations: `1` succeeded (`200 CONFIRMED`), `3` rejected cleanly (`409 Conflict`) under `PESSIMISTIC_WRITE` locking.

---

## 5. Security Controls

- **Token Lifecycle**: Short-lived JWT access tokens (`jti` UUID) + opaque SHA-256 hashed refresh tokens rotated on each `/refresh`. Replaying a revoked refresh token triggers immediate `revokeAllForUser` persisted outside rollback (`@Transactional(noRollbackFor = UnauthorizedException.class)`). `/logout` revokes both refresh token and access-token `jti` immediately via Redis (`sg:jwt:revoked:<jti>`) or bounded in-memory map when Redis is disabled.
- **Authorization & Anti-Fraud**: Group RBAC (`OWNER`, `ADMIN`, `MEMBER`, `VIEWER`) enforced per endpoint and STOMP subscription. Settlement confirmation enforces non-payer receiver confirmation (`403` on self-confirm). `AuditLogService` and `FraudDetectionService` execute in `Propagation.REQUIRES_NEW` so security rejections (`403`, `409` duplicate UTR) persist even when outer requests abort.
- **Upload & Rate Limiting**: Receipts require valid MIME type and binary magic bytes (`PNG`, `JPEG`, `WEBP`, `PDF`, `<= 10 MB`). `RateLimitingFilter` enforces sliding `60/min` auth and `40/min` AI windows (`HTTP 429 RATE_LIMIT_EXCEEDED`).

---

## 6. Release Notes — `v2.0.0` (Branch `feat/splitgraph-v2`)

- Added integer-paise financial ledger, Greedy/Exact/Bitmask strategies, DFS cycle detection, and What-If simulator.
- Added verified UPI settlement workflow (`PENDING -> INITIATED -> PAYMENT_REPORTED -> CONFIRMED / DISPUTED / FAILED`), row-level `PESSIMISTIC_WRITE` concurrency locking, duplicate UTR detection, and OpenPDF receipt/analytics exports.
- Added JWT + refresh rotation + replay detection + `jti` revocation, Group RBAC, Redis rate limiting, and authenticated STOMP WebSocket collaboration.
- Added FastAPI PaddleOCR + Tesseract fallback receipt scanning and verified-tool financial AI assistant.
- Added Flyway V1→V2 non-destructive PostgreSQL 16 migration (`baseline-on-migrate=true`) and 5-service Docker Compose deployment.
