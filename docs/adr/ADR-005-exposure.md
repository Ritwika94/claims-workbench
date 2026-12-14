# ADR-005: How outstanding liability exposure is modelled

**Decision.** Exposure per claim = `max(reserve − paid, 0)` while the claim is *open*
(NEW, UNDER_REVIEW, PENDING_INFO, INVESTIGATION, APPROVED); zero once settled, denied or closed.
Portfolio and per-adjuster totals are aggregated in SQL (`group by currency, status, type`) and reported
**per currency** because six markets means six currencies and there is no FX source in scope.

**Controls.** Reserve changes require a reason, are audited, cannot go below paid, and are bounded by the
adjuster's authority. Claims with no reserve after intake are flagged `NO_RESERVE` so exposure is not silently
understated. "Needs attention" rules (first-contact SLA, stale, unassigned-high-priority, no-reserve) are computed
at read time so they cannot drift.

**Next.** Daily FX table for a single-currency view; IBNR/incurred-but-not-reported is out of scope.
