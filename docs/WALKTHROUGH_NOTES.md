# Walkthrough preparation (15–20 min presentation)

1. **Problem framing (2 min)** – adjuster pain: fragmented tools; what they need: caseload triage, safe
   state changes, liability visibility, evidence, partner comms.
2. **Architecture (4 min)** – diagram: React SPA → REST (problem+json) → Spring Boot (domain/service/repo) →
   H2/Postgres; outbox dispatcher → partner gateway. Walk ADR-001…006 headlines.
3. **Live demo (6 min)** – (a) Overview "needs attention" → caseload; (b) open a claim; try to approve with no
   reserve (422), set reserve above your authority as Priya (403), switch to Marcus and succeed;
   (c) two browser tabs: change a claim in one, act in the other → stale-data banner; (d) send a message to a
   repairer, watch QUEUED → retrying → SENT (30% simulated failure); (e) upload a bad file.
4. **Failure handling (2 min)** – optimistic locking, atomic command + audit, idempotency key, compensation on
   file write, timeouts/retries/last-known-data in the UI.
5. **Gaps and next steps (2 min)** – README "Known gaps" in priority order; own the trade-offs.

Likely challenge questions: why not microservices / Kafka / GraphQL / Redux? how would this scale to 10M
claims (indexes, read replicas, search engine)? what if two adjusters approve simultaneously? how do you audit
a reserve change? how would you add multi-market access control?
