package com.protectyou.claims.domain;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class ClaimDomainTest {
    private final Instant now = Instant.parse("2026-12-14T10:00:00Z");

    private Claim newClaim() {
        Policy p = new Policy("POL-1", "Holder", ClaimType.MOTOR, "SG", "SGD", bd("80000"), bd("500"),
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        Claimant c = new Claimant("Jane Doe", "jane@example.com", "123");
        return new Claim("CLM-1", p, c, ClaimType.MOTOR, Priority.NORMAL, LocalDate.of(2026, 12, 10), "Here",
                "Rear-ended at the lights", now);
    }

    private static BigDecimal bd(String v) { return new BigDecimal(v); }

    @Test
    void stateMachineAllowsHappyPathAndRejectsShortcuts() {
        assertTrue(ClaimStatus.NEW.canTransitionTo(ClaimStatus.UNDER_REVIEW));
        assertFalse(ClaimStatus.NEW.canTransitionTo(ClaimStatus.SETTLED));
        assertFalse(ClaimStatus.CLOSED.canTransitionTo(ClaimStatus.UNDER_REVIEW));
        assertTrue(ClaimStatus.DENIED.canTransitionTo(ClaimStatus.UNDER_REVIEW), "appeal reopens a denied claim");
    }

    @Test
    void invalidTransitionIsRejectedWithStableCode() {
        Claim c = newClaim();
        DomainRuleException e = assertThrows(DomainRuleException.class,
                () -> c.transitionTo(ClaimStatus.SETTLED, bd("100"), now));
        assertEquals("INVALID_TRANSITION", e.getCode());
    }

    @Test
    void cannotApproveWithoutReserve() {
        Claim c = newClaim();
        c.transitionTo(ClaimStatus.UNDER_REVIEW, null, now);
        DomainRuleException e = assertThrows(DomainRuleException.class,
                () -> c.transitionTo(ClaimStatus.APPROVED, null, now));
        assertEquals("RESERVE_REQUIRED", e.getCode());
    }

    @Test
    void settlementCannotExceedReserveAndReleasesExposure() {
        Claim c = newClaim();
        c.transitionTo(ClaimStatus.UNDER_REVIEW, null, now);
        c.changeReserve(bd("1000"), now);
        c.transitionTo(ClaimStatus.APPROVED, null, now);
        assertEquals(0, bd("1000").compareTo(c.outstandingExposure()));

        assertThrows(DomainRuleException.class, () -> c.transitionTo(ClaimStatus.SETTLED, bd("1500"), now));
        assertThrows(DomainRuleException.class, () -> c.transitionTo(ClaimStatus.SETTLED, null, now));

        c.transitionTo(ClaimStatus.SETTLED, bd("900"), now);
        assertEquals(0, bd("900").compareTo(c.getPaidAmount()));
        assertEquals(0, BigDecimal.ZERO.compareTo(c.outstandingExposure()), "settled claims carry no exposure");
    }

    @Test
    void reserveCannotGoBelowPaidOrNegativeOrOnClosedClaim() {
        Claim c = newClaim();
        assertThrows(DomainRuleException.class, () -> c.changeReserve(bd("-1"), now));
        c.transitionTo(ClaimStatus.DENIED, null, now);
        c.transitionTo(ClaimStatus.CLOSED, null, now);
        assertEquals("CLAIM_NOT_OPEN",
                assertThrows(DomainRuleException.class, () -> c.changeReserve(bd("10"), now)).getCode());
    }

    @Test
    void policyCoverageWindowIsInclusive() {
        Policy p = new Policy("P", "H", ClaimType.MOTOR, "SG", "SGD", bd("1"), bd("1"),
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31));
        assertTrue(p.covers(LocalDate.of(2026, 1, 1)));
        assertTrue(p.covers(LocalDate.of(2026, 12, 31)));
        assertFalse(p.covers(LocalDate.of(2025, 12, 31)));
    }
}
