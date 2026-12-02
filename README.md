# SplitGraph V2 — Graph-Based Group Expense Optimizer & Intelligent UPI Settlement Platform

[![Java 17+](https://img.shields.io/badge/Java-17%2B-orange)](#4-technology-stack)
[![Spring Boot 3.5](https://img.shields.io/badge/Spring%20Boot-3.5.16-brightgreen)](#4-technology-stack)
[![React 18 + TypeScript](https://img.shields.io/badge/React-18%20%2B%20TypeScript-blue)](#4-technology-stack)
[![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-336791)](#6-database-er-diagram)
[![FastAPI AI Service](https://img.shields.io/badge/FastAPI-AI%20%2B%20OCR-009688)](#4-technology-stack)

---

## 1. Project Overview

**SplitGraph V2** models shared group expenses as a **Directed Weighted Debt Graph** and applies pluggable cash-flow minimization algorithms (**Dual Max-Heap Greedy**, **Branch-and-Bound Exact Backtracking**, **Bitmask Subset DP**, and **3-Color DFS Cycle Detection**) using exact **integer-paise (`long` / `BIGINT`)** precision. Final minimized transfers generate verifiable **UPI payment intents & QR codes** backed by an explicit confirmation state machine, real-time **STOMP WebSocket** collaboration, **PaddleOCR + Tesseract** receipt scanning, a **What-If Settlement Simulator**, **Fraud & Audit Governance**, and **PDF/CSV reporting**.

---

## 2. Problem Statement

Shared hostel, roommate, and travel expenses quickly degrade into dense $O(N^2)$ webs of pairwise IOUs containing circular debt loops ($A \to B \to C \to A$) and floating-point rounding drift. Standard splitters also treat clicking a UPI payment link as proof of payment, creating premature debt clearing and disputes. SplitGraph V2 solves all three problems:
1. **Zero-drift precision:** All arithmetic runs exclusively in integer paise (`1 INR = 100 paise`) with zero-sum conservation invariants.
2. **Minimum transaction reduction:** Circular debts are surfaced via $O(V + E)$ DFS, and transfers are minimized down to $\le N - 1$ (and optimal $N - K$ when partitioned) edges.
3. **Verifiable settlement lifecycle:** Opening a UPI intent/QR transitions only to `INITIATED`; debt is reduced **only** after the payer submits a UTR (`PAYMENT_REPORTED`) and the receiver explicitly confirms receipt (`CONFIRMED`), protected by idempotency keys, duplicate-UTR fraud alerts, and `PESSIMISTIC_WRITE` row locks.

---

## 3. Key Features

- **Exact Integer-Paise Splitting:** Supports `EQUAL` splits (remainder `+1 paise` distributed deterministically) and `EXACT` custom splits with strict total validation.
- **Pluggable DSA Optimization Engine:** Compare `GREEDY`, `EXACT`, and `BITMASK` strategies side-by-side with live JVM wall-clock telemetry, step-by-step algorithm animation, and automatic `GREEDY` fallback on large/dense groups.
- **Verified UPI Payment State Machine:** `PENDING -> INITIATED -> PAYMENT_REPORTED -> CONFIRMED / DISPUTED / FAILED`, one-tap `upi://pay` deep-links, QR SVG modal, receiver-only confirmation enforcement, and OpenPDF settlement receipts.
- **Real-Time Multi-User Collaboration:** Authenticated STOMP WebSocket (`/ws`) push updates on expenses, memberships, plans, and payment events with automatic JWT refresh on reconnect.
- **AI Receipt Scanner & Grounded Assistant:** FastAPI microservice (`ai-service/`) running PaddleOCR (background-warmed) + `tesseract` fallback with mandatory user review/approval, plus a group-scoped financial Q&A assistant backed strictly by verified Java tool calls.
- **What-If Simulator & Governance:** Non-mutating scenario testing, Recharts spending analytics with CSV/PDF exports, fraud risk scoring (`0–100`), and immutable `REQUIRES_NEW` audit trails.
- **Zero-Downtime V1 Compatibility:** Preserves all legacy V1 REST endpoints (`/api/groups/**`) and upgrades V1 databases non-destructively via Flyway `V1` → `V2`.

---

## 4. Technology Stack

| Layer | Technologies |
|---|---|
| **Backend Core** | Java 17+, Spring Boot 3.5.16, Spring Data JPA, Spring Security (JWT + BCrypt), Spring WebSocket (STOMP), OpenPDF, Springdoc OpenAPI |
| **Database & Cache** | PostgreSQL 16 (production), H2 in PostgreSQL compatibility mode (dev/test), Flyway SQL Migrations (`V1` + `V2`), Redis 7 (JWT revocation & distributed rate limiting) |
| **Frontend SPA** | React 18, TypeScript 5.6, Vite 6 (`React.lazy` route/component splitting), Tailwind CSS, TanStack Query v5, React Hook Form + Zod, Vis.js (`vis-network`), Recharts, `qrcode.react`, `@stomp/stompjs` |
| **AI Microservice** | Python 3.11, FastAPI, Uvicorn, PaddleOCR + Tesseract OCR fallback, Pillow, PyPDF, HTTPX (OpenAI-compatible / LM Studio provider + verified deterministic fallback) |
| **Testing & DevOps** | JUnit 5, MockMvc, Vitest + React Testing Library, Playwright (Chromium E2E), Pytest, Docker Multi-Stage Builds, Docker Compose, Nginx + TLS reverse proxy config |

---

## 5. Architecture Diagram

```text
+-------------------------------------------------------------------------+
| React 18 + TypeScript SPA (Vite code-split chunks, served via Nginx)   |
|  - Lazy routes + Vis.js / Recharts / QR dynamic chunks                  |
|  - STOMP WebSocket client (beforeConnect JWT refresh)                   |
+----------------------------+-------------------------------+------------+
                             | HTTPS REST (/api/v2/**)       | WSS (/ws)
                             v                               v
+-------------------------------------------------------------------------+
| Spring Boot 3.5 Backend (:8080)                                         |
|  - Security: JWT + JTI Revocation, Refresh Rotation, RBAC, Rate Limit  |
|  - Financial Core: Integer-Paise Splits, PESSIMISTIC_WRITE Settlement  |
|  - DSA Engine: Greedy, Exact Backtracking, Bitmask DP, 3-Color DFS     |
|  - Governance: REQUIRES_NEW Audit Logs, Fraud Scoring, OpenPDF Exports |
+---------+---------------------------+--------------------------+--------+
          | JDBC + Flyway             | Lettuce                  | Internal REST
          v                           v                          v
+------------------+        +-------------------+      +------------------+
| PostgreSQL 16    |        | Redis 7           |      | FastAPI AI (:8000)|
| (16 App Tables   |        | (sg:jwt:revoked,  |      | PaddleOCR +      |
|  + flyway hist)  |        |  sg:rl rate keys) |      | Tesseract + LLM  |
+------------------+        +-------------------+      +------------------+
```

---

## 6. Database ER Diagram

Verified on PostgreSQL 16 via Flyway (`V1__v1_baseline_schema.sql` + `V2__v2_enterprise_schema.sql`): **17** relations (**16** application tables + `flyway_schema_history`), **25** foreign keys, **17** primary keys, **2** table unique constraints, and **43** indexes.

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
        varchar platform_role
        boolean active
    }
    expense_groups {
        bigint id PK
        varchar group_name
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
        bigint amount_paise
        varchar split_type
        varchar category
        varchar status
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
```

---

## 7. DSA Algorithm Explanations

1. **Net Balance Aggregation & Zero-Sum Verification:** Iterates active expenses and confirmed settlements once in $O(E)$ time using integer `long` paise maps, deducting confirmed settlements while preserving $\sum_{u \in G} \text{netBalance}(u) = 0$.
2. **3-Color DFS Cycle Detection (`CycleDetector`):** Builds a net pairwise directed adjacency graph and traverses unvisited nodes (`UNVISITED` / `VISITING` / `VISITED`) with an active recursion stack to extract circular debt cycles (e.g., `Rahul -> Karthik -> Ananya -> Rahul`) and cycle bottlenecks.
3. **Greedy Dual Max-Heap (`GreedySettlementStrategy`):** Places creditors (`balance > 0`) and debtors (`|balance| > 0`) into two max-heaps, repeatedly matching the largest creditor with the largest debtor for `min(credit, debt)` paise until both heaps drain.
4. **Exact Branch-and-Bound Backtracking (`ExactSettlementStrategy`):** Cancels exact zero-sum pairs in $O(M)$, then explores debt-elimination matchings bounded to $M \le 18$ non-zero members and `500,000` search states, guaranteeing global minimum transfers without over-transfers.
5. **Bitmask Subset-Partition DP (`BitmaskSettlementStrategy`):** Computes prefix subset sums over $2^M$ masks and partitions non-zero balances into the maximum $K$ disjoint zero-sum subsets via submask enumeration, yielding proven minimum $M - K$ transactions for $M \le 16$. Larger/dense groups automatically fall back to `GREEDY`.

---

## 8. Algorithm Complexity & Measured Performance

### DSA Time & Space Complexity

| Algorithm | Time Complexity | Space Complexity | Bounds & Fallback |
|---|---|---|---|
| **Balance Aggregation** | $O(E)$ | $O(N)$ | Runs across all active expenses & confirmed settlements |
| **DFS Cycle Detection** | $O(V + E)$ | $O(V + E)$ | Bounded cycle report for UI inspection |
| **Greedy Dual Max-Heap** | $O(N \log N)$ | $O(N)$ | Scales smoothly to 100+ members (`4.836 ms` for 100 members / 400 expenses) |
| **Exact Backtracking** | Bounded exponential | $O(M)$ | $M \le 18$ non-zero users, max `500,000` states; auto-fallback to `GREEDY` |
| **Bitmask DP Partition** | $O(3^M)$ | $O(2^M)$ | $M \le 16$ non-zero users; auto-fallback to `GREEDY` |

### Measured Backend & Frontend Performance

- **DSA Scaling (`SplitGraphV2DsaTest` on JVM):** `10` members (`1.763 ms`), `16` members (`2.242 ms`), `18` members (`1.239 ms` w/ fallback), `25` members (`1.922 ms` w/ fallback), `100` members / `400` expenses (`4.836 ms` Greedy).
- **Concurrency (`SplitGraphV2IntegrationTest`):** `6` concurrent expense POSTs (`186.25 ms` total); `4` concurrent settlement confirmations under `PESSIMISTIC_WRITE` (`1` `200 CONFIRMED`, `3` `409 Conflict`).
- **Frontend Production Bundle Optimization (Vite 6):**

| Metric | Before Optimization | After Code Splitting | Delta |
|---|---|---|---|
| **Main Entry JS Chunk** | `1,428.55 kB` (`414.63 kB` gzip) | **`42.51 kB`** (`12.14 kB` gzip) | **-97.0%** initial entry chunk |
| **Rollup `>500 kB` Warnings** | `1` warning (monolithic bundle) | **`0` warnings** | Eliminated |
| **On-Demand Feature Chunks** | Bundled eagerly | `vendor-vis` (`499.20 kB`), `vendor-recharts` (`435.10 kB`), `vendor-qr` (`16.69 kB`), per-route chunks (`3.46–19.18 kB`) | Loaded only on visited routes |

---

## 9. API Documentation

Interactive Swagger UI is enabled in dev at `/swagger-ui.html` (disabled by default in `prod` via `SWAGGER_UI_ENABLED=false`). Complete endpoint schemas live in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#3-rest--websocket-api-reference). Key groups:
- **Auth (`/api/v2/auth`):** `POST /register`, `/login`, `/refresh`, `/logout`, `GET|PATCH /me`, `POST /me/password`
- **Groups & Expenses (`/api/v2/groups`):** `GET|POST /`, `POST /{id}/members`, `PATCH /{id}/members/{uid}/role`, `GET|POST /{id}/expenses`, `PATCH /{id}/expenses/{eid}`, `POST /{id}/expenses/{eid}/cancel`
- **Optimization (`/api/v2/groups/{id}/optimization`):** `GET /graph`, `POST /run`, `GET /plans`, `GET /cycles`, `POST /simulate`
- **Settlements (`/api/v2/settlements`):** `GET /`, `POST /{id}/initiate`, `/{id}/report`, `/{id}/confirm`, `/{id}/dispute`, `GET /{id}/receipt` (PDF)
- **Analytics & AI (`/api/v2/analytics`, `/api/v2/ai`):** `GET /overview`, `/export/csv`, `/export/pdf`, `POST /receipts/scan`, `POST /receipts/{id}/approve`, `POST /assistant/chat`
- **Governance & Real-Time:** `/api/v2/fraud/**`, `/api/v2/audit/groups/{id}`, `/api/v2/notifications/**`, legacy `/api/groups/**`, STOMP `/ws`

---

## 10. Security Architecture

- **JWT & Immediate Revocation:** Short-lived HS256 JWTs (`jti` UUID) checked against Redis (`sg:jwt:revoked:<jti>`) or bounded local cache on every HTTP and STOMP `CONNECT` frame. Refresh tokens are SHA-256 hashed, rotated single-use, and replay-protected via `@Transactional(noRollbackFor = UnauthorizedException.class)` (`revokeAllForUser`).
- **RBAC & Anti-Fraud:** Per-group `OWNER`/`ADMIN`/`MEMBER`/`VIEWER` enforcement on HTTP + STOMP `SUBSCRIBE /topic/groups/{id}`; settlement confirmation blocks self-confirmation (`403`); security rejections persist in `REQUIRES_NEW` audit/fraud transactions.
- **Input, Rate Limit & Prod Guards:** Magic-byte upload validation (`PNG`/`JPEG`/`WEBP`/`PDF`), sliding-window rate limits (`60/min` auth, `40/min` AI returning HTTP `429`), strict CORS allowlist, Nginx security headers + gzip, and `ProductionSecurityValidator` failing fast if dev secrets or wildcard CORS appear in `prod` profile.

---

## 11. Screenshots

| Financial Overview (Dark Mode) | Financial Overview (Light Mode) |
|---|---|
| ![Dashboard Dark](docs/screenshots/dashboard-dark.png) | ![Dashboard Light](docs/screenshots/dashboard-light.png) |

| Dual Debt Graph & Strategy Benchmarks | Debtor Scan & Pay UPI QR Modal |
|---|---|
| ![Graph Optimizer](docs/screenshots/graph-optimizer.png) | ![UPI QR Modal](docs/screenshots/upi-qr-modal.png) |

| Analytics & Member Breakdown | AI Receipt OCR & Manual Approval |
|---|---|
| ![Analytics](docs/screenshots/analytics-charts.png) | ![Receipt OCR](docs/screenshots/receipt-ocr.png) |

| Grounded AI Financial Assistant | Mobile Responsive View (`390x844`) |
|---|---|
| ![AI Assistant](docs/screenshots/ai-assistant.png) | ![Mobile Responsive](docs/screenshots/mobile-responsive.png) |

---

## 12. Docker Setup (Development & Production)

### Local Development
Copy [.env.development.example](.env.development.example) to `.env` if customizing ports/credentials, then start all 5 containers:
```bash
docker compose up --build -d
```
- **Frontend SPA:** `http://localhost:3000` (set `FRONTEND_PORT=3001` if port `3000` is occupied)
- **Backend API & Swagger:** `http://localhost:8080/swagger-ui.html`
- **AI Microservice Health:** `http://localhost:8000/health`

### Production Deployment (TLS + Required Secrets)
1. Copy [.env.production.example](.env.production.example) to `.env` and populate generated `JWT_SECRET`, `DATABASE_PASSWORD`, `AI_INTERNAL_TOKEN`, and HTTPS `CORS_ALLOWED_ORIGINS`.
2. Mount [deploy/nginx-tls.conf.example](deploy/nginx-tls.conf.example) on your TLS edge proxy (TLS 1.2/1.3 + HSTS + `/ws` upgrade) in front of `frontend`.
3. Launch with the hardened `prod` profile override:
```bash
docker compose -f docker-compose.yml -f docker-compose.prod.yml --env-file .env up -d --build
```

**Demo Credentials (Pre-seeded `Hostel Room 304`):**
- Owner: `rahul.sharma@college.edu` / `SplitGraph@2026`
- Roommates: `karthik.nair@college.edu`, `ananya.iyer@college.edu`, `vikram.patel@college.edu` / `SplitGraph@2026`
- Platform Admin: `admin@splitgraph.app` / `Admin@2026`

---

## 13. Test Results

| Suite | Command | Verified Result |
|---|---|---|
| **Backend (JUnit 5 + MockMvc + Concurrency + DSA)** | `.\mvnw.cmd clean verify` | **21/21 passed** (`0` failures, `0` errors, `0` skipped) |
| **Frontend Unit & Build** | `cd frontend && npm test && npm run build` | **3/3 Vitest passed**; TypeScript + Vite split build succeeded |
| **Playwright Chromium E2E** | `cd frontend && npm run test:e2e` | **2/2 end-to-end journeys passed (`28.9s`)**, `0` console errors |
| **AI Microservice** | `cd ai-service && python -m pytest -v` | **3/3 Pytest passed** |
| **PostgreSQL 16 + Flyway V1→V2** | `--spring.profiles.active=postgres` + `splitgraph_v1_upgrade_test` | V1 baseline + V2 migration & paise backfill verified; 17 relations, 25 FKs |
| **Docker Compose 24-Step E2E** | `docker compose ps` + live HTTP/Redis script | All 5 services healthy/up; 24/24 API steps + Redis `sg:*` keys verified |

---

## 14. Known Limitations

1. **External LLM Provider Optional:** When no OpenAI-compatible inference server listens at `LLM_BASE_URL`, AI Assistant chat transparently uses `FASTAPI_VERIFIED_FALLBACK` (deterministic answers backed strictly by verified Java ledger metrics).
2. **Chart/Graph Vendor Chunks Remain ~435–500 kB Cached:** While initial entry bundle dropped to `42.51 kB`, `vis-network` (`499.20 kB`) and `recharts` (`435.10 kB`) still load on `/app/graph`, `/app`, and `/app/analytics` (cached immutably by Nginx after first load).
3. **Production TLS Requires Edge Termination:** [docker-compose.prod.yml](docker-compose.prod.yml) terminates HTTP at `frontend:80` and expects an external TLS proxy (template provided in [deploy/nginx-tls.conf.example](deploy/nginx-tls.conf.example)) for HTTPS termination.
4. **Browser Test Isolation Cleanup:** Playwright E2E creates uniquely timestamped users/groups (`Date.now()`) in PostgreSQL without post-test database truncation so seeded demo state stays untouched.
