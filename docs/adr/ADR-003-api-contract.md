# ADR-003: API contract shaped around the adjuster workflow

**Context.** The brief leaves the contract to the candidate ("who defines it?").

**Decision.** Backend-defined, resource-oriented REST + JSON, documented with OpenAPI (springdoc).
* *Screen-shaped reads:* `GET /claims/{id}` aggregates claim, policy, claimant, timeline, documents, messages and
  allowed actions – one call renders the claim screen.
* *Commands are explicit, not generic PATCH:* `/transition`, `/reserve`, `/assignment`, `/notes` – each has
  its own validation and audit event.
* *Commands return the new claim* so the UI replaces its cache without a second request.
* *Concurrency in the contract:* commands carry `expectedVersion`; mismatch → `409 STALE_VERSION` with the
  current version.
* *Errors:* RFC 7807 `application/problem+json` with stable `code` (UI switches on code, never on text).
* *Listing:* server-side filter + sort (whitelisted keys) + paging (max 100).
* *Async:* `202 Accepted` + `Idempotency-Key` for repairer messages.

**Alternatives.** GraphQL (flexible reads but heavier for a small, known set of screens); generic CRUD +
client-side workflow (leaks rules to the client).

**Consequences.** TS types are hand-mirrored today; generating them from `/v3/api-docs` is the next step.
