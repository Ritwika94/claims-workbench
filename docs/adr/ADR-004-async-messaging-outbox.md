# ADR-004: Partner messaging is asynchronous via a transactional outbox

**Context.** Calling a partner API can be slow, fail, or time out. Holding an adjuster's request (and a DB
connection) open for that is unacceptable; losing the message silently is worse.

**Decision.** `POST …/messages` writes the message (status `QUEUED`) and an audit event in one local
transaction and returns `202`. `OutboxDispatcher` polls due rows, calls `RepairerGateway` **outside** any DB
transaction, then records `SENT`, or reschedules with exponential backoff (`base * 2^(attempt-1)`), or marks
`FAILED` after `max-attempts` (visible in the UI with a manual Retry). A lease (`SENDING` + future
`next_attempt_at`) lets rows recover if the process dies mid-send. `Idempotency-Key` makes client retries safe.

**Delivery semantics.** At-least-once (the partner must tolerate a rare duplicate; in production we would pass
the message id as the partner-side idempotency key).

**Alternatives.** Synchronous call (blocks, no retry); message broker (right at scale, overkill locally);
`@Async` fire-and-forget (loses messages on restart).

**Limits.** Single-instance assumption – see README gap #3.
