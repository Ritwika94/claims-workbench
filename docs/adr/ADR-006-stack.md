# ADR-006: Technology choices

| Layer | Choice | Why | Alternative considered |
|---|---|---|---|
| Backend | Java 21 + Spring Boot 3 | Constraint (Java or .NET); mature transactions, validation, JPA, scheduling | .NET (equally valid; chose Java for toolchain availability) |
| DB | H2 file mode, PostgreSQL mode, Flyway | Zero-install run; migrations portable to PostgreSQL (target) | SQLite (weaker Hibernate/Flyway story), Docker Postgres (extra prerequisite for reviewers) |
| Persistence | Spring Data JPA + Specifications | Dynamic search filters without string-built SQL; `@Version` optimistic locking | jOOQ/JDBC (more control, more code) |
| Frontend | React + TypeScript + Vite | Dense, interactive workflow UI; strong typing of the API contract; fast dev loop | Server-rendered (Thymeleaf/HTMX): simpler but weaker for polling, optimistic UX and rich filtering |
| Server state | TanStack Query | The UI is mostly server state: caching, dedup, background refetch, invalidation, retry policy | Redux (boilerplate for no gain here); local state only (re-implements a cache) |
| UI state | Component state + URL hash | Filters/selection are local; hash gives deep links to claims | Router library (not needed for 3 views) |

**State management approach.** Server state is owned by TanStack Query (stale time 5 s, polling 10–30 s per
screen, `keepPreviousData`, retry only on network/5xx). Commands write the returned claim into the cache and
invalidate list/dashboard queries. The only client state is filters, the active tab and form drafts.
