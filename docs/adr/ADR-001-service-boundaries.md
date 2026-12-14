# ADR-001: One backend service (modular monolith)

**Status:** accepted

**Context.** The brief asks whether the backend is one service or several. Claims, reserves, status and the
audit trail must change together or not at all (a reserve change without its audit event, or an approval
without a reserve, is a regulatory problem). Messaging, documents and exposure reporting are logically
separable.

**Decision.** One Spring Boot deployable with clear internal modules (`domain`, `service`, `repo`, `web`;
messaging has its own service, port (`RepairerGateway`) and dispatcher).

**Alternatives.** *Microservices* (claims / documents / messaging): independent scaling and ownership, but
distributed transactions, more infra and a bigger failure surface – not justified by a one-team, 3-hour scope.
*Serverless functions*: poor fit for long-lived transactional workflows.

**Consequences.** Simple local run and strong consistency. Extraction seams exist: the outbox table and
`RepairerGateway` port make messaging the first candidate to split out; documents behind `DocumentService`
can move to object storage.
