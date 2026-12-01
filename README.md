# SplitGraph — Graph-Based Group Expense Optimizer & UPI Settlement Engine

> A full-stack group expense splitter that models shared roommate/trip debts as a **Directed Weighted Graph**, detects circular debt loops via **DFS**, minimizes settlement transfers using **Dual Max-Heaps** in $O(N \log N)$ time, and generates one-tap **UPI payment deep links & QR codes**.

---

## What It Does

When roommates or friends split dozens of overlapping expenses, direct person-to-person repayments create unnecessary transfers and circular debt chains (e.g. *Rahul → Karthik → Ananya → Rahul*). **SplitGraph** eliminates redundant transfers:

1. **Net Balance Aggregation ($O(E)$):** Collapses all equal and exact expense splits into a single net position per member.
2. **Circular Debt Detection (DFS):** Runs a 3-color Depth-First Search on the pairwise debt adjacency graph to uncover circular debt loops and highlight them on the interactive graph UI.
3. **Cash-Flow Minimization ($O(N \log N)$):** Uses Dual PriorityQueues (Max-Heaps) to greedily match the largest creditor with the largest debtor, producing the minimum settlement transactions.
4. **One-Tap UPI Settlement:** Generates standards-compliant `upi://pay?pa=...&pn=...&am=...&cu=INR` deep links and scannable desktop QR codes for every settlement card.

---

## System Architecture

```text
Browser UI (HTML5 + Tailwind CSS + Vis.js + QRCode.js)
        │  REST / JSON (fetch)
        ▼
Controller Layer (GroupController, ExpenseController) + GlobalExceptionHandler
        │
        ▼
Service Layer (GroupService, ExpenseService)
        ├──▶ DSA Engine (DebtSimplifierEngine — pure Java, zero external graph libs)
        │      ├── Step 1: HashMap<User, Double> Net Balance Aggregation
        │      ├── Step 2: DFS Circular Debt Cycle Detector
        │      └── Step 3: Dual Max-Heap Cash-Flow Minimizer + UPI Link Builder
        └──▶ Repository Layer (Spring Data JPA + H2 / PostgreSQL)
```

### Package Structure

```text
src/main/java/com/splitgraph/
├── SplitGraphApplication.java
├── config/DataSeeder.java              # Preloads "Hostel Room 304" with 4 members & 5 expenses
├── controller/
│   ├── ExpenseController.java
│   └── GroupController.java
├── dsa/
│   └── DebtSimplifierEngine.java       # Core graph & heap simplification engine
├── dto/                                # Immutable Java 17 records for API contracts
├── exception/                          # GlobalExceptionHandler + custom HTTP exceptions
├── model/                              # User, ExpenseGroup, Expense, SplitType
├── repository/                         # JPA repositories with @EntityGraph fetch joins
└── service/                            # GroupService, ExpenseService
```

---

## DSA Complexity Analysis

Let $N$ = number of group members and $E$ = total split entries across all expenses in the group:

| Phase | Data Structure / Algorithm | Time Complexity | Space Complexity |
|---|---|---|---|
| **1. Net Balance Aggregation** | `HashMap<User, Double>` + exact 2-decimal rounding | $O(E)$ | $O(N)$ |
| **2. Raw Graph & Cycle Detection** | Pairwise adjacency `Map` + 3-color DFS with recursion stack | $O(E + N^2)$ | $O(N^2)$ |
| **3. Cash-Flow Minimization** | Dual `PriorityQueue` Max-Heaps (Creditors & Debtors) | $O(N \log N)$ | $O(N)$ |

Because each greedy heap match settles at least one member completely to `₹0.00`, the simplified plan requires at most $N - 1$ transactions.

---

## REST API Reference

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/api/groups` | Create a new expense group |
| `GET` | `/api/groups` | List all groups with members and expense counts |
| `GET` | `/api/groups/{groupId}` | Fetch details for a single group |
| `POST` | `/api/groups/{groupId}/members` | Enroll a friend (`name`, `email`, `upiId`) into a group |
| `POST` | `/api/groups/{groupId}/expenses` | Record an `EQUAL` or `EXACT` split expense |
| `GET` | `/api/groups/{groupId}/expenses` | List all raw expenses in a group |
| `DELETE` | `/api/groups/{groupId}/expenses/{expenseId}` | Delete an expense and recalculate settlements |
| `GET` | `/api/groups/{groupId}/simplify` | Run DFS cycle detection & heap optimization; returns raw edges, cycles, net balances, and UPI transactions |

---

## Quick Start

### Prerequisites
- **Java 17+** (verified on JDK 17+)
- Maven Wrapper (`./mvnw` / `mvnw.cmd`) is included — no global Maven installation required.

### 1. Run the Application (H2 In-Memory Database)

```bash
# Windows
.\mvnw.cmd spring-boot:run

# macOS / Linux
./mvnw spring-boot:run
```

Open **http://localhost:8080** in your browser.
The app automatically seeds **"Hostel Room 304"** with 4 roommates (`Rahul Sharma`, `Karthik Nair`, `Ananya Iyer`, `Vikram Patel`) and 5 overlapping expenses containing a circular debt (`Rahul -> Karthik -> Ananya -> Rahul`).

- **H2 Console:** `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:mem:splitgraphdb`, User: `sa`, empty password)

### 2. Run with PostgreSQL (Optional Production Profile)

Set environment variables and run with the `postgres` profile:

```bash
.\mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=postgres
```

Uses `DATABASE_URL`, `DATABASE_USERNAME`, and `DATABASE_PASSWORD` (see [application-postgres.properties](src/main/resources/application-postgres.properties)).

### 3. Run the Test Suite

```bash
.\mvnw.cmd test
```

Includes:
- `DebtSimplifierEngineTest`: circular debt cancellation (`A -> B -> C -> A` -> 0 transactions), multi-person optimization + UPI deep links, and floating-point precision (`₹100` split 3 ways).
- `GroupExpenseControllerIntegrationTest`: full Spring Boot + H2 + MockMvc end-to-end API tests.
