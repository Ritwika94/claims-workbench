# ADR-002: Business rules live in the domain, the UI renders what is allowed

**Decision.** The lifecycle state machine (`ClaimStatus.allowedNext`), reserve/settlement invariants and
authority limits are enforced in `Claim` / `ClaimService`. `GET /claims/{id}` returns `allowedTransitions`.

**Why.** Rules duplicated in the UI drift. Any other client (batch job, partner API) gets identical rules.
The UI stays dumb and testable: it shows buttons for what the server says is legal and surfaces the server's
rule error `code` and message.

**Trade-off.** An extra round trip is needed to learn a rejection that a client-side check could have
pre-empted; acceptable because rejections are rare and the allowed-transition list prevents the common ones.

**Rules implemented.** Transition table; reserve > 0 before approval; settlement requires an amount and cannot
exceed reserve (reserve cannot drop below paid); denial requires a reason; reserve/approval limited by
adjuster authority (403); claims must match the policy product and the policy cover period.
