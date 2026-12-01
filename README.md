# SplitGraph V2 — Graph-Based Group Expense Optimizer & Intelligent UPI Settlement Platform

> Production-oriented collaborative financial platform with **integer-paise precision (`BIGINT`)**, **pluggable DSA settlement strategies**, **JWT + RBAC security**, **verified UPI lifecycle tracking**, **WebSocket STOMP real-time collaboration**, **PaddleOCR + LLM assistant microservice**, **What-If simulator**, and **React + TypeScript + Tailwind** fintech dashboard.

---

## Architecture Overview

```text
React + TypeScript + Vite SPA (frontend/)
        │  REST (/api/v2/**) + STOMP WebSocket (/ws)
        ▼
Spring Boot 3.5 Backend (src/main/java/com/splitgraph/)
  ├── Security: JWT Access + Refresh Token Rotation, BCrypt, Group RBAC, Rate Limiting
  ├── Financial Core: Integer Paise (long / BIGINT), Zero-Sum & Split Invariants
  ├── DSA Engine: Greedy Dual Max-Heap, Exact Backtracking, Bitmask DP, 3-Color DFS Cycles
  ├── Settlement Lifecycle: PENDING -> INITIATED -> PAYMENT_REPORTED -> CONFIRMED / DISPUTED
  ├── Governance: Fraud Anomaly Risk Scoring (0-100) + Immutable Audit Logs + PDF/CSV Exports
  ├── Persistence: PostgreSQL + Flyway (V1 baseline + V2 enterprise schema) + Redis cache/rate-limit
  └── AI Gateway ──▶ Python FastAPI Microservice (ai-service/) [PaddleOCR + Configurable LLM]
```

---

## Database & Entity Relationships (Flyway)

Migrations live in `src/main/resources/db/migration/`:
- `V1__v1_baseline_schema.sql`: Preserves V1 tables (`users`, `expense_groups`, `group_members`, `expenses`, `expense_splits`).
- `V2__v2_enterprise_schema.sql`: Non-destructive upgrade adding `amount_paise` / `owed_paise` (`BIGINT`), `role`, `refresh_tokens`, `settlement_plans`, `settlements`, `payments`, `receipts`, `receipt_items`, `audit_logs`, `notifications`, `fraud_events`, `ai_conversations`, `ai_messages`.

---

## DSA Complexity & Bounds

| Strategy | Algorithm | Time Complexity | Bounds / Fallback |
|---|---|---|---|
| `GREEDY` | Dual `PriorityQueue` Max-Heaps | $O(N \log N)$ | Heuristic, scales cleanly (100+ members in ~13 ms) |
| `EXACT` | Backtracking + Zero-Sum Pair Pruning | Bounded backtracking | Bounded to $M \le 18$ & `500k` search states; auto-falls back to `GREEDY` |
| `BITMASK` | Bitmask DP Zero-Sum Subset Partition | $O(3^M)$ | Proven exact minimum ($M - K$); bounded to $M \le 16$; auto-falls back to `GREEDY` |
| `CycleDetector` | 3-Color DFS + Recursion Stack | $O(V + E)$ | Surfaces circular debt paths & bottleneck paise |

---

## Quick Start

### 1. Run via Docker Compose (Full Stack: PostgreSQL 16 + Redis 7 + AI Service + Backend + Frontend)

Copy [.env.example](.env.example) to `.env` before production deployments and set strong `JWT_SECRET`, `DATABASE_PASSWORD`, and `AI_INTERNAL_TOKEN` values.

```bash
docker compose up --build
```
- **Frontend UI:** http://localhost:3000 (override host port if `3000` is busy via `FRONTEND_PORT=3001 docker compose up --build`)
- **Backend API & Swagger:** http://localhost:8080/swagger-ui.html
- **AI Microservice Health:** http://localhost:8000/health

Full architecture topology, Mermaid database ER diagram, REST/STOMP API docs, measured DSA benchmarks, security controls, and `v2.0.0` release notes live in [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

### 2. Local Development (Zero External DB Required)

**Backend (H2 PostgreSQL-mode + Flyway):**
```bash
./mvnw spring-boot:run
```
**Frontend (Vite Dev Server):**
```bash
cd frontend && npm install && npm run dev
```
**AI Microservice (FastAPI):**
```bash
cd ai-service && pip install -r requirements.txt && uvicorn app.main:app --port 8000
```

### Demo Credentials (Pre-seeded `Hostel Room 304`)
- **Group Owner:** `rahul.sharma@college.edu` / `SplitGraph@2026`
- **Roommates:** `karthik.nair@college.edu`, `ananya.iyer@college.edu`, `vikram.patel@college.edu` / `SplitGraph@2026`
- **Platform Admin:** `admin@splitgraph.app` / `Admin@2026`

---

## Running Automated Tests

- **Backend (JUnit 5 + MockMvc + Concurrency + Flyway + DSA Benchmarks):** `./mvnw clean verify` (Windows: `.\mvnw.cmd clean verify`)
- **Frontend (Vitest + React Testing Library + TypeScript Build):** `cd frontend && npm test && npm run build`
- **AI Microservice (Pytest):** `cd ai-service && python -m pytest -v`
