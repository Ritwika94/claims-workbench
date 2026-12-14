package com.protectyou.claims.service;

import com.protectyou.claims.config.AppProperties;
import com.protectyou.claims.domain.Claim;
import com.protectyou.claims.domain.ClaimStatus;
import com.protectyou.claims.domain.Priority;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * "What needs my attention?" computed at read time from claim state, so it can never drift out of date.
 * Keep in sync with {@link ClaimSpecifications} (the SQL form of the same rules, used for filtering).
 */
@Component
public class AttentionRules {
    private final AppProperties props;

    public AttentionRules(AppProperties props) { this.props = props; }

    public List<String> evaluate(Claim c, Instant now) {
        List<String> reasons = new ArrayList<>();
        ClaimStatus s = c.getStatus();
        if (!s.isOpen()) return reasons;
        if (s == ClaimStatus.NEW
                && c.getReportedAt().isBefore(now.minus(Duration.ofHours(props.firstContactSlaHours())))) {
            reasons.add("FIRST_CONTACT_OVERDUE");
        }
        if (c.getLastActivityAt().isBefore(now.minus(Duration.ofDays(props.staleAfterDays())))) {
            reasons.add("STALE");
        }
        if (c.getAssignedAdjuster() == null
                && (c.getPriority() == Priority.HIGH || c.getPriority() == Priority.URGENT)) {
            reasons.add("UNASSIGNED_HIGH_PRIORITY");
        }
        if (s != ClaimStatus.NEW && c.getReserveAmount().signum() == 0) {
            reasons.add("NO_RESERVE");
        }
        return reasons;
    }
}
