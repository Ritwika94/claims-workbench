# ProtectYou Claims Workbench

A full-stack claims workbench for adjusters: manage a caseload, review claim detail, move claims through a
governed lifecycle, set reserves, attach documents, message partner repairers, and see outstanding liability.

* **Backend** – Java 21, Spring Boot 3.3, Spring Data JPA, Flyway, H2 (file mode), springdoc OpenAPI
* **Frontend** – React 18, TypeScript, Vite, TanStack Query
* **Tests** – JUnit 5 + MockMvc (backend), Vitest + Testing Library (frontend)

```
claims-workbench/
├── backend/            Spring Boot service (REST API, domain, persistence, async outbox)
├── frontend/           React SPA
├── docs/               API notes, architecture decision records (ADRs), AI Working Journal
└── README.md
```

## Run locally

Prerequisites: **JDK 21**, **Maven 3.9+**, **Node 20+**.

```bash
# 1) Backend  → http://localhost:8080   (Swagger UI: /swagger-ui.html, OpenAPI: /v3/api-docs)
cd backend
mvn spring-boot:run

# 2) Frontend → http://localhost:5173   (proxies /api to :8080)
cd frontend
npm install
npm run dev
```

On first start the backend creates `backend/data/claims.mv.db` and seeds ~40 realistic claims across six
markets (SG, HK, AU, MY, TH, ID), 5 adjusters and partner repairers. Delete `backend/data/` to reset.
Pick who you are with the **"Acting as"** dropdown (top right). Priya Raman owns SG claims and has a low
approval authority – good for demonstrating the authority-limit rule.

```bash
# Tests
cd backend  && mvn test
cd frontend && npm test          # also: npm run typecheck, npm run build
```

Config lives in `backend/src/main/resources/application.yml` (stale/SLA thresholds, outbox retry,
simulated partner failure rate `app.repairer-gateway.failure-rate`, default 30% so you can watch retries).

## What an adjuster can do

| Need | Where |
|---|---|
| "What's on my plate and what's burning?" | **Overview**: open claims, *needs attention* count, exposure per currency. **Caseload**: filters (mine / everyone / unassigned, status, type, search), sort, ⚠ flags |
| Review a claim | Claim page: claimant, policy & cover period, loss details, live exposure, full audit timeline |
| Move a claim forward | Buttons are generated from the server's `allowedTransitions`; business rules enforced server-side |
| Control liability | Set reserve (with reason, within personal authority); approve/settle only within reserve |
| Evidence | Upload PDF/JPEG/PNG/text (type + magic-byte validated, 10 MB) and download |
| Talk to repairers | Message queued instantly, delivered in the background, auto-retried, manual retry if it fails |
| Collaborate safely | Optimistic locking: if a colleague changed the claim you get a clear "reloaded latest version" notice |

## Key design decisions

Full reasoning is in [`docs/adr`](docs/adr). The short version:

1. **One backend service (modular monolith), not microservices.** One team, one database, strong
   consistency needs (reserve ↔ status ↔ audit). Packages are split `domain / service / repo / web` so a
   module (e.g. messaging) could be extracted later. *(ADR-001)*
2. **The backend owns the rules; the UI never re-implements them.** The claim lifecycle state machine,
   reserve/settlement invariants and authority limits live in the `Claim` aggregate. The API returns
   `allowedTransitions`, so the UI renders what is legal rather than guessing. *(ADR-002)*
3. **API shaped around the adjuster's workflow.** `GET /api/claims/{id}` returns everything the claim
   screen needs (claim, policy, timeline, documents, messages, allowed actions) in one call;
   commands return the fresh claim so the UI updates in one round trip. List/search is server-side
   filtered, sorted (whitelisted) and paged. Errors are RFC 7807 `problem+json` with a stable `code`.
   *(ADR-003)*
4. **Sync vs async.** Anything that changes claim state is synchronous and transactional. Contacting a
   partner repairer is slow and unreliable, so it is **async via a transactional outbox**: the API
   returns `202 Accepted` after one local transaction; a dispatcher delivers with exponential backoff
   and gives up to `FAILED` (visible + retryable). *(ADR-004)*
5. **Failure handling.**
   * *Stale data / lost updates* – `@Version` optimistic locking; commands carry `expectedVersion`;
     409 `STALE_VERSION` → UI reloads and warns. Notes are append-only and deliberately do not take the
     lock, so they never invalidate someone else's edit.
   * *Partial writes* – each command is one DB transaction (state + audit event atomically). Document
     upload writes the file then the row and deletes the file if the transaction doesn't commit.
   * *Duplicate submits / retries* – message sending requires an `Idempotency-Key`; replays return the
     original message.
   * *Slow responses* – UI request timeout (15 s), retry only transient errors, keeps the last good data
     visible (`keepPreviousData`, "showing last known data" banner), background polling for freshness.
6. **Outstanding liability exposure** = Σ max(reserve − paid, 0) over *open* claims, per currency (no FX
   source in scope, so currencies are never summed). Settling/denying/closing releases the reserve.
   Reserve changes are authority-limited and audited with a reason. *(ADR-005)*
7. **Database: H2 (file) in PostgreSQL mode + Flyway.** Zero-install for reviewers, real SQL migrations that
   run unchanged on PostgreSQL – the intended production target. **Frontend: React + TanStack Query**
   because the workbench is server-state heavy (lists, polling, mutations, cache invalidation) and
   Query gives caching, dedup and background refresh without a hand-rolled store. *(ADR-006)*

## Domain model

`Policy 1—* Claim *—1 Claimant`, `Claim *—0..1 Adjuster`, `Claim 1—* ClaimEvent` (append-only audit/timeline),
`Claim 1—* ClaimDocument`, `Claim 1—* ClaimMessage *—1 Repairer`.
Lifecycle: `NEW → UNDER_REVIEW ⇄ PENDING_INFO / INVESTIGATION → APPROVED → SETTLED → CLOSED`, with
`DENIED` (reason required; can be re-opened on appeal or closed).

## API overview

Interactive docs at `/swagger-ui.html`. All writes send `X-Adjuster-Id`.

| Method & path | Purpose |
|---|---|
| `GET /api/claims?status=&type=&assigneeId=&unassigned=&q=&attention=&sort=&dir=&page=&size=` | Search caseload |
| `GET /api/claims/{id}` | Full claim view |
| `POST /api/claims` | Register claim (validates policy, product, cover period) |
| `POST /api/claims/{id}/transition` | `{to, expectedVersion, reason?, settlementAmount?}` |
| `PUT /api/claims/{id}/reserve` | `{amount, expectedVersion, reason}` |
| `PUT /api/claims/{id}/assignment` | `{adjusterId, expectedVersion}` |
| `POST /api/claims/{id}/notes` | Append a note |
| `POST /api/claims/{id}/documents` · `GET …/documents/{docId}/content` | Upload / download |
| `POST /api/claims/{id}/messages` (+ `Idempotency-Key`) · `POST …/messages/{mid}/retry` | Queue / retry repairer message |
| `GET /api/dashboard?adjusterId=` | Open claims, attention count, exposure per currency |
| `GET /api/adjusters` · `GET /api/repairers?market=` | Reference data |

Status codes: `400` bad input · `403` not allowed (authority) · `404` · `409` stale version ·
`413` file too large · `422` business rule · `202` accepted for async work.

## Known gaps – and what I would tackle next

Honest list, in priority order:

1. **Authentication/authorization.** Identity is an `X-Adjuster-Id` header (isolated in `ActorService`).
   Next: OIDC/JWT, role- and market-based access (an adjuster should only see their market).
2. **Verified build in this submission.** See "Status of verification" below.
3. **Multi-node outbox.** The dispatcher assumes one instance; for several, claim rows with
   `SELECT … FOR UPDATE SKIP LOCKED` (or move to a broker).
4. **Real-time updates.** Polling (10–30 s) today; SSE/WebSocket for push when scale warrants it.
5. **Documents.** Local disk → object storage, async antivirus scan, per-claim access checks, retention.
6. **FX-aware exposure** (daily rates table) and exposure by peril/market; reserve history chart.
7. **Observability** (structured logs, metrics on outbox lag, tracing) and load/perf testing of search
   (indexes exist for status, assignee, activity; needs real data volume).
8. **E2E tests** (Playwright) on top of the existing unit/integration pyramid; OpenAPI-generated TS client
   to remove hand-maintained types.
9. **Approval workflow** (four-eyes) instead of a hard authority block.

## Status of verification

* Frontend: `npm run typecheck`, `npm test` (10 tests) and `npm run build` were run and pass.
* Backend: the code and tests were written against Spring Boot 3.3.5 / Java 21, but the environment in which
  this project was authored could not reach Maven Central, so **`mvn test` has not been executed yet**.
  Please run `cd backend && mvn test` first; if anything fails it will be small compile/config issues.
  (Tracked in `docs/AI_WORKING_JOURNAL.md`.)

## AI usage

AI assistance was used throughout; see [`docs/AI_WORKING_JOURNAL.md`](docs/AI_WORKING_JOURNAL.md).
