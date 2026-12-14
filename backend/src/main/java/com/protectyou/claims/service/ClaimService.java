package com.protectyou.claims.service;

import com.protectyou.claims.config.AppProperties;
import com.protectyou.claims.domain.*;
import com.protectyou.claims.repo.*;
import com.protectyou.claims.service.Exceptions.*;
import com.protectyou.claims.web.Dtos.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimService {
    private final ClaimRepository claims;
    private final PolicyRepository policies;
    private final ClaimantRepository claimants;
    private final AdjusterRepository adjusters;
    private final RepairerRepository repairers;
    private final ClaimEventRepository events;
    private final ClaimDocumentRepository documents;
    private final ClaimMessageRepository messages;
    private final ClaimMapper mapper;
    private final AppProperties props;
    private final Clock clock;

    public ClaimService(ClaimRepository claims, PolicyRepository policies, ClaimantRepository claimants,
                        AdjusterRepository adjusters, RepairerRepository repairers, ClaimEventRepository events,
                        ClaimDocumentRepository documents, ClaimMessageRepository messages, ClaimMapper mapper,
                        AppProperties props, Clock clock) {
        this.claims = claims; this.policies = policies; this.claimants = claimants; this.adjusters = adjusters;
        this.repairers = repairers; this.events = events; this.documents = documents; this.messages = messages;
        this.mapper = mapper; this.props = props; this.clock = clock;
    }

    // ---------------------------------------------------------------- reads

    @Transactional(readOnly = true)
    public PageDto<ClaimSummary> search(ClaimSpecifications.Criteria criteria, Pageable pageable) {
        Instant now = clock.instant();
        Page<Claim> page = claims.findAll(ClaimSpecifications.from(criteria, props, now), pageable);
        List<ClaimSummary> items = page.getContent().stream().map(c -> mapper.summary(c, now)).toList();
        return new PageDto<>(items, page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ClaimDetail get(Long id) {
        Claim c = load(id);
        Instant now = clock.instant();
        Map<Long, String> repairerNames = repairers.findAll().stream()
                .collect(Collectors.toMap(Repairer::getId, Repairer::getName));
        return new ClaimDetail(
                mapper.summary(c, now), mapper.policy(c.getPolicy()), mapper.claimant(c.getClaimant()),
                c.getLossDate(), c.getLossLocation(), c.getDescription(), mapper.allowed(c),
                events.findByClaimIdOrderByCreatedAtDescIdDesc(id).stream().map(mapper::event).toList(),
                documents.findByClaimIdOrderByUploadedAtDesc(id).stream().map(mapper::document).toList(),
                messages.findByClaimIdOrderByCreatedAtDescIdDesc(id).stream()
                        .map(m -> mapper.message(m, repairerNames.getOrDefault(m.getRepairerId(), "Unknown")))
                        .toList());
    }

    public Claim load(Long id) {
        return claims.findWithDetailsById(id)
                .orElseThrow(() -> new NotFoundException("Claim " + id + " not found."));
    }

    // ---------------------------------------------------------------- commands

    @Transactional
    public ClaimDetail create(CreateClaimRequest req, Adjuster actor) {
        Instant now = clock.instant();
        Policy policy = policies.findByPolicyNumber(req.policyNumber().trim())
                .orElseThrow(() -> new DomainRuleException("POLICY_NOT_FOUND",
                        "No policy found with number " + req.policyNumber() + "."));
        if (policy.getProduct() != req.type()) {
            throw new DomainRuleException("POLICY_PRODUCT_MISMATCH",
                    "Policy " + policy.getPolicyNumber() + " is a " + policy.getProduct() + " policy, not " + req.type() + ".");
        }
        if (req.lossDate().isAfter(LocalDate.ofInstant(now, ZoneOffset.UTC))) {
            throw new DomainRuleException("LOSS_DATE_IN_FUTURE", "The date of loss cannot be in the future.");
        }
        if (!policy.covers(req.lossDate())) {
            throw new DomainRuleException("LOSS_OUTSIDE_COVER",
                    "The date of loss is outside the policy period (" + policy.getStartDate() + " to " + policy.getEndDate() + ").");
        }
        Claimant claimant = claimants.save(new Claimant(req.claimantName().trim(), req.claimantEmail(), req.claimantPhone()));
        String number = nextClaimNumber(now);
        Claim claim = new Claim(number, policy, claimant, req.type(),
                req.priority() == null ? Priority.NORMAL : req.priority(),
                req.lossDate(), req.lossLocation(), req.description().trim(), now);
        claim.assignTo(actor, now);
        claim = claims.save(claim);
        events.save(new ClaimEvent(claim.getId(), EventType.CLAIM_CREATED, actor.getName(), null, ClaimStatus.NEW,
                "Claim registered against policy " + policy.getPolicyNumber(), now));
        return get(claim.getId());
    }

    @Transactional
    public ClaimDetail transition(Long id, TransitionRequest req, Adjuster actor) {
        Claim claim = load(id);
        checkVersion(claim, req.expectedVersion());
        Instant now = clock.instant();
        ClaimStatus from = claim.getStatus();
        if (req.to() == ClaimStatus.DENIED && (req.reason() == null || req.reason().trim().length() < 5)) {
            throw new DomainRuleException("REASON_REQUIRED", "A reason (at least 5 characters) is required to deny a claim.");
        }
        if (req.to() == ClaimStatus.APPROVED && claim.getReserveAmount().compareTo(actor.getAuthorityLimit()) > 0) {
            throw new ForbiddenException("AUTHORITY_LIMIT_EXCEEDED",
                    "The reserve of " + claim.getReserveAmount() + " exceeds your approval authority of "
                            + actor.getAuthorityLimit() + ". Escalate to a senior adjuster.");
        }
        claim.transitionTo(req.to(), req.settlementAmount(), now);
        StringBuilder detail = new StringBuilder();
        if (req.reason() != null && !req.reason().isBlank()) detail.append(req.reason().trim());
        if (req.to() == ClaimStatus.SETTLED) {
            if (detail.length() > 0) detail.append(" — ");
            detail.append("Settlement paid: ").append(req.settlementAmount()).append(' ').append(claim.getCurrency());
        }
        events.save(new ClaimEvent(id, EventType.STATUS_CHANGED, actor.getName(), from, req.to(),
                detail.length() == 0 ? null : detail.toString(), now));
        claims.saveAndFlush(claim);
        return get(id);
    }

    @Transactional
    public ClaimDetail changeReserve(Long id, ReserveRequest req, Adjuster actor) {
        Claim claim = load(id);
        checkVersion(claim, req.expectedVersion());
        if (req.amount().compareTo(actor.getAuthorityLimit()) > 0) {
            throw new ForbiddenException("AUTHORITY_LIMIT_EXCEEDED",
                    "A reserve of " + req.amount() + " exceeds your authority of " + actor.getAuthorityLimit()
                            + ". Escalate to a senior adjuster.");
        }
        Instant now = clock.instant();
        BigDecimal old = claim.getReserveAmount();
        claim.changeReserve(req.amount(), now);
        events.save(new ClaimEvent(id, EventType.RESERVE_CHANGED, actor.getName(), null, null,
                "Reserve " + old + " → " + req.amount() + " " + claim.getCurrency() + ". " + req.reason().trim(), now));
        claims.saveAndFlush(claim);
        return get(id);
    }

    @Transactional
    public ClaimDetail assign(Long id, AssignRequest req, Adjuster actor) {
        Claim claim = load(id);
        checkVersion(claim, req.expectedVersion());
        if (!claim.getStatus().isOpen()) {
            throw new DomainRuleException("CLAIM_NOT_OPEN", "Only open claims can be reassigned.");
        }
        Adjuster target = adjusters.findById(req.adjusterId())
                .orElseThrow(() -> new NotFoundException("Adjuster " + req.adjusterId() + " not found."));
        Instant now = clock.instant();
        String previous = claim.getAssignedAdjuster() == null ? "unassigned" : claim.getAssignedAdjuster().getName();
        claim.assignTo(target, now);
        events.save(new ClaimEvent(id, EventType.ASSIGNED, actor.getName(), null, null,
                "Assigned from " + previous + " to " + target.getName(), now));
        claims.saveAndFlush(claim);
        return get(id);
    }

    /** Notes are append-only and do not take the optimistic lock: two people adding notes never conflict. */
    @Transactional
    public ClaimDetail addNote(Long id, NoteRequest req, Adjuster actor) {
        load(id);
        Instant now = clock.instant();
        events.save(new ClaimEvent(id, EventType.NOTE, actor.getName(), null, null, req.text().trim(), now));
        claims.touch(id, now);
        return get(id);
    }

    // ---------------------------------------------------------------- helpers

    private void checkVersion(Claim claim, Long expected) {
        if (expected == null || !expected.equals(claim.getVersion())) {
            throw new StaleVersionException(claim.getVersion());
        }
    }

    private String nextClaimNumber(Instant now) {
        return "CLM-" + now.atZone(ZoneOffset.UTC).getYear() + "-" + String.format("%06d", claims.nextClaimSequence());
    }
}
