package com.protectyou.claims.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * Claim lifecycle. The transition table lives in the domain (not the UI) so that every client sees the
 * same rules; the API also returns {@code allowedTransitions} so the UI never has to hard-code them.
 */
public enum ClaimStatus {
    NEW, UNDER_REVIEW, PENDING_INFO, INVESTIGATION, APPROVED, DENIED, SETTLED, CLOSED;

    /** Statuses in which the insurer still carries potential liability for the claim. */
    public static final Set<ClaimStatus> OPEN = EnumSet.of(NEW, UNDER_REVIEW, PENDING_INFO, INVESTIGATION, APPROVED);

    public Set<ClaimStatus> allowedNext() {
        return switch (this) {
            case NEW -> EnumSet.of(UNDER_REVIEW, DENIED);
            case UNDER_REVIEW -> EnumSet.of(PENDING_INFO, INVESTIGATION, APPROVED, DENIED);
            case PENDING_INFO -> EnumSet.of(UNDER_REVIEW, DENIED);
            case INVESTIGATION -> EnumSet.of(UNDER_REVIEW, APPROVED, DENIED);
            case APPROVED -> EnumSet.of(SETTLED);
            case DENIED -> EnumSet.of(UNDER_REVIEW, CLOSED);   // UNDER_REVIEW = reopen after appeal
            case SETTLED -> EnumSet.of(CLOSED);
            case CLOSED -> EnumSet.noneOf(ClaimStatus.class);
        };
    }

    public boolean canTransitionTo(ClaimStatus next) {
        return allowedNext().contains(next);
    }

    public boolean isOpen() {
        return OPEN.contains(this);
    }
}
