# AI Working Journal

> **Read me first (candidate):** this journal is a mandatory, *personal* deliverable. The entries below record
> what actually happened while the AI assistant (Claude) generated this project. Sections marked
> **✍ YOUR TURN** are intentionally blank: add your own decisions, overrides and reflections after you have
> read the code, run it, and challenged it. Do not submit the blanks, and do not claim overrides you did not
> make — the panel will probe this in the walkthrough.

## 0. Setup
| Item | Detail |
|---|---|
| Tool | Claude (Claude Code harness), model `claude-sonnet-5-5` |
| Scope given to the AI | Whole assignment brief (Chubb CECI Fullstack take-home) |
| Human involvement so far | Supplied the brief, chose to allow Maven Central access, asked for the full project |

## 1. Interaction log

### 1.1 Decomposition and stack choice
* **Asked the AI to:** build the Claims Workbench from the brief.
* **AI decided:** Java 21/Spring Boot (the sandbox had a JDK and Maven but no .NET); React+TS+Vite; H2 in
  PostgreSQL mode with Flyway; modular monolith; state machine in the domain; transactional outbox for repairer
  messages; optimistic locking; exposure per currency.
* **Human review:** ✍ YOUR TURN — which of these do you agree with? Which would you change and why?

### 1.2 Environment blocker (AI hit a wall, human unblocked)
* Maven could not download dependencies: the sandbox proxy blocked `repo.maven.apache.org` (HTTP 403), and Maven
  was not using the proxy until `~/.m2/settings.xml` was configured. The AI configured the proxy, then asked
  the human to allow the host (this decision is the human's: network policy).
* After the human allowed the host the proxy port had changed and the allow-list still did not apply to the
  running session, so the AI could not compile or run the backend tests. **Consequence: the backend was written
  without a compiler in the loop.** The AI decided to keep going and state this plainly rather than present
  unverified code as verified. ✍ YOUR TURN — run `mvn test` and record every failure here; each is evidence of
  where the AI was wrong.

### 1.3 Mistakes the AI made and corrected itself (during authoring)
| # | What went wrong | How it was caught | Fix |
|---|---|---|---|
| 1 | Frontend type error: with `placeholderData`, `q.data` is possibly `undefined` in the list view | `tsc --noEmit` | Branch on `!q.data` instead of `isPending` |
| 2 | Test file had an unused parameter (`init`) rejected by `noUnusedParameters` | `tsc --noEmit` | Removed it |
| 3 | `ExposureBreakdown` DTO had a `claims` field that was always `0` (misleading contract) | Self-review while writing the service | Removed the field from DTO and service |
| 4 | `ClaimMessage.markSending()` had no lease, so a crash mid-send could strand a row | Self-review of the outbox design | Added `leaseUntil` and a "due or expired lease" query |
| 5 | Notes first bumped `last_activity_at` through the entity, which would increment `@Version` and make other editors' in-flight edits look stale | Reasoning about the lock semantics | Bulk `UPDATE` (`ClaimRepository.touch`) that does not touch `version` |

### 1.4 Design points the human should be able to defend (likely panel questions)
* Why a modular monolith and not microservices? (ADR-001)
* Why `409` for stale version and `422` for business rules? (ADR-003)
* What happens if the partner API is down for an hour? If the app crashes mid-send? (ADR-004)
* Why is exposure never summed across currencies? (ADR-005)
* What does the authority limit do, and what would four-eyes approval look like? (README gap #9)
* ✍ YOUR TURN — add answers in your own words.

## 2. Overrides and critical engagement (human)
✍ YOUR TURN. Examples of what belongs here once *you* have done it: a rule you changed after review, a place
where the AI's design was over- or under-engineered, a test you added for a case the AI missed, a naming or
structure change. Include the reasoning. (Empty by design — none have been made yet.)

## 3. Reflection on AI's impact on pace and quality
Observations from authoring (AI side):
* Scaffolding the full stack, schema, DTOs, tests and docs was fast; the dominant delays were environmental
  (blocked package repository), not intellectual.
* Quality risk: code that is generated without a compiler in the loop looks plausible but is unproven. The
  frontend benefited from a tight typecheck/test loop and the backend did not — a concrete illustration of why
  the verification loop matters more than generation speed.
* Biggest judgement calls (state machine placement, outbox, locking granularity) came from the brief's guiding
  questions; the AI mapped each guiding question to a concrete mechanism and ADR.

✍ YOUR TURN — your own reflection: where did AI speed you up, where did you have to slow down, what did you
verify, and what would you not trust it with?
