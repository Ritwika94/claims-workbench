package com.protectyou.claims.service;

import com.protectyou.claims.config.AppProperties;
import com.protectyou.claims.domain.*;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.domain.Specification;

public final class ClaimSpecifications {
    private ClaimSpecifications() {}

    public record Criteria(Set<ClaimStatus> statuses, ClaimType type, String market, Long assigneeId,
                           boolean unassigned, Priority priority, String query, boolean attentionOnly) {}

    public static Specification<Claim> from(Criteria c, AppProperties props, Instant now) {
        return (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            if (c.statuses() != null && !c.statuses().isEmpty()) p.add(root.get("status").in(c.statuses()));
            if (c.type() != null) p.add(cb.equal(root.get("type"), c.type()));
            if (c.market() != null && !c.market().isBlank()) p.add(cb.equal(root.get("market"), c.market()));
            if (c.priority() != null) p.add(cb.equal(root.get("priority"), c.priority()));
            if (c.unassigned()) {
                p.add(cb.isNull(root.get("assignedAdjuster")));
            } else if (c.assigneeId() != null) {
                p.add(cb.equal(root.get("assignedAdjuster").get("id"), c.assigneeId()));
            }
            if (c.query() != null && !c.query().isBlank()) {
                String like = "%" + c.query().trim().toLowerCase() + "%";
                Join<Claim, Claimant> claimant = root.join("claimant");
                Join<Claim, Policy> policy = root.join("policy");
                p.add(cb.or(
                        cb.like(cb.lower(root.get("claimNumber")), like),
                        cb.like(cb.lower(claimant.get("fullName")), like),
                        cb.like(cb.lower(policy.get("policyNumber")), like),
                        cb.like(cb.lower(root.get("description")), like)));
            }
            if (c.attentionOnly()) {
                Instant firstContactCutoff = now.minus(Duration.ofHours(props.firstContactSlaHours()));
                Instant staleCutoff = now.minus(Duration.ofDays(props.staleAfterDays()));
                Predicate open = root.get("status").in(ClaimStatus.OPEN);
                Predicate overdueFirstContact = cb.and(cb.equal(root.get("status"), ClaimStatus.NEW),
                        cb.lessThan(root.get("reportedAt"), firstContactCutoff));
                Predicate stale = cb.and(open, cb.lessThan(root.get("lastActivityAt"), staleCutoff));
                Predicate unassignedUrgent = cb.and(open, cb.isNull(root.get("assignedAdjuster")),
                        root.get("priority").in(Priority.HIGH, Priority.URGENT));
                Predicate noReserve = cb.and(open, cb.notEqual(root.get("status"), ClaimStatus.NEW),
                        cb.equal(root.get("reserveAmount"), java.math.BigDecimal.ZERO));
                p.add(cb.or(overdueFirstContact, stale, unassignedUrgent, noReserve));
            }
            return cb.and(p.toArray(new Predicate[0]));
        };
    }
}
