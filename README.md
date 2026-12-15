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
## Known gaps and what I would do next

1. **Real authentication.** Identity is only an `X-Adjuster-Id` header, so anyone can act as any adjuster. I would add proper login (OIDC/JWT) and take the adjuster from the token.
2. **Policy rules not applied.** The policy deductible and sum insured are stored but not yet enforced when setting reserves and settlements.
3. **Real queue for repairer messages.** The outbox stays, but a publisher would send to a queue such as SQS. The repairer gateway is simulated, and repairer replies by email are not handled.
4. **Paging only on the caseload.** The timeline, documents and messages on one claim are loaded in full, which is fine now but not for very large claims.
5. **No import of existing claims** from spreadsheets or the legacy system.
6. **No screens for adjusters and repairers.** They are lookup lists only, with no workload views or admin.
7. **Search and tests.** Search would need indexes or full-text search at scale, and I would add end-to-end UI tests.



## Status of verification

* Frontend: `npm run typecheck`, `npm test` (10 tests) and `npm run build` were run and pass.
* Backend: the code and tests were written against Spring Boot 3.3.5 / Java 21, but the environment in which
  this project was authored could not reach Maven Central, so **`mvn test` has not been executed yet**.
  Please run `cd backend && mvn test` first; if anything fails it will be small compile/config issues.
  (Tracked in `docs/AI_WORKING_JOURNAL.md`.)
## Status of verification

* **Backend:** `mvn clean install` was run on macOS 14.4 (Apple Silicon) with JDK 21 and Maven 3.10.3. All N tests passed (domain rules, document safety, API integration, outbox retry). The app starts and seeds demo data.
* **Frontend:** `npm run typecheck`, `npm test` (10 tests) and `npm run build` pass.
* **Manual check:** I ran both servers and used the Overview, Caseload and New claim screens in the browser.

## AI usage

AI assistance was used throughout; see [`docs/AI_WORKING_JOURNAL.md`](docs/AI_WORKING_JOURNAL.md).
