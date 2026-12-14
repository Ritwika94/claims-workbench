package com.protectyou.claims.service;

import com.protectyou.claims.domain.*;
import com.protectyou.claims.web.Dtos.*;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class ClaimMapper {
    private final AttentionRules attention;

    public ClaimMapper(AttentionRules attention) { this.attention = attention; }

    public ClaimSummary summary(Claim c, Instant now) {
        Adjuster a = c.getAssignedAdjuster();
        return new ClaimSummary(c.getId(), c.getClaimNumber(), c.getType(), c.getStatus(), c.getPriority(),
                c.getMarket(), c.getCurrency(), c.getClaimant().getFullName(), c.getPolicy().getPolicyNumber(),
                a == null ? null : new PartyRef(a.getId(), a.getName()),
                c.getReserveAmount(), c.getPaidAmount(), c.outstandingExposure(),
                c.getReportedAt(), c.getLastActivityAt(), attention.evaluate(c, now), c.getVersion());
    }

    public PolicyDto policy(Policy p) {
        return new PolicyDto(p.getPolicyNumber(), p.getHolderName(), p.getProduct(), p.getCurrency(),
                p.getSumInsured(), p.getDeductible(), p.getStartDate(), p.getEndDate());
    }

    public ClaimantDto claimant(Claimant c) { return new ClaimantDto(c.getFullName(), c.getEmail(), c.getPhone()); }

    public EventDto event(ClaimEvent e) {
        return new EventDto(e.getId(), e.getType(), e.getActor(), e.getFromStatus(), e.getToStatus(),
                e.getDetail(), e.getCreatedAt());
    }

    public DocumentDto document(ClaimDocument d) {
        return new DocumentDto(d.getId(), d.getFileName(), d.getContentType(), d.getSizeBytes(), d.getCategory(),
                d.getUploadedBy(), d.getUploadedAt());
    }

    public MessageDto message(ClaimMessage m, String repairerName) {
        return new MessageDto(m.getId(), m.getRepairerId(), repairerName, m.getBody(), m.getStatus(),
                m.getAttempts(), m.getLastError(), m.getCreatedBy(), m.getCreatedAt(), m.getSentAt());
    }

    public List<ClaimStatus> allowed(Claim c) { return List.copyOf(c.getStatus().allowedNext()); }
}
