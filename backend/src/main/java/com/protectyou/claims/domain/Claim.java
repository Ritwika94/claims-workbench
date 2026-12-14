package com.protectyou.claims.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Aggregate root. All state changes go through the intention-revealing methods below so that invariants
 * (state machine, reserve >= paid) cannot be bypassed by callers. {@code version} gives optimistic locking.
 */
@Entity
@Table(name = "claim")
public class Claim {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "claim_number")
    private String claimNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "policy_id")
    private Policy policy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "claimant_id")
    private Claimant claimant;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_adjuster_id")
    private Adjuster assignedAdjuster;

    @Enumerated(EnumType.STRING)
    private ClaimType type;
    private String market;
    private String currency;

    @Enumerated(EnumType.STRING)
    private ClaimStatus status;

    @Enumerated(EnumType.STRING)
    private Priority priority;

    @Column(name = "loss_date")
    private LocalDate lossDate;
    @Column(name = "loss_location")
    private String lossLocation;
    private String description;

    @Column(name = "reserve_amount")
    private BigDecimal reserveAmount = BigDecimal.ZERO;
    @Column(name = "paid_amount")
    private BigDecimal paidAmount = BigDecimal.ZERO;

    @Column(name = "reported_at")
    private Instant reportedAt;
    @Column(name = "last_activity_at")
    private Instant lastActivityAt;

    @Version
    private Long version;

    protected Claim() {}

    public Claim(String claimNumber, Policy policy, Claimant claimant, ClaimType type, Priority priority,
                 LocalDate lossDate, String lossLocation, String description, Instant now) {
        this.claimNumber = claimNumber;
        this.policy = policy;
        this.claimant = claimant;
        this.type = type;
        this.market = policy.getMarket();
        this.currency = policy.getCurrency();
        this.status = ClaimStatus.NEW;
        this.priority = priority;
        this.lossDate = lossDate;
        this.lossLocation = lossLocation;
        this.description = description;
        this.reportedAt = now;
        this.lastActivityAt = now;
    }

    /** Applies a lifecycle transition, enforcing the state machine and per-target business rules. */
    public void transitionTo(ClaimStatus next, BigDecimal settlementAmount, Instant now) {
        if (!status.canTransitionTo(next)) {
            throw new DomainRuleException("INVALID_TRANSITION",
                    "Cannot move a claim from " + status + " to " + next + ".");
        }
        if (next == ClaimStatus.APPROVED && reserveAmount.signum() <= 0) {
            throw new DomainRuleException("RESERVE_REQUIRED",
                    "Set a reserve greater than zero before approving the claim.");
        }
        if (next == ClaimStatus.SETTLED) {
            if (settlementAmount == null || settlementAmount.signum() <= 0) {
                throw new DomainRuleException("SETTLEMENT_AMOUNT_REQUIRED",
                        "A settlement amount greater than zero is required to settle a claim.");
            }
            BigDecimal newPaid = paidAmount.add(settlementAmount);
            if (newPaid.compareTo(reserveAmount) > 0) {
                throw new DomainRuleException("SETTLEMENT_EXCEEDS_RESERVE",
                        "Settlement would bring total paid to " + newPaid + ", above the reserve of " + reserveAmount
                                + ". Increase the reserve first.");
            }
            this.paidAmount = newPaid;
        }
        this.status = next;
        this.lastActivityAt = now;
    }

    public void changeReserve(BigDecimal newReserve, Instant now) {
        if (newReserve.signum() < 0) {
            throw new DomainRuleException("INVALID_RESERVE", "Reserve cannot be negative.");
        }
        if (!status.isOpen()) {
            throw new DomainRuleException("CLAIM_NOT_OPEN", "Reserve can only be changed on an open claim.");
        }
        if (newReserve.compareTo(paidAmount) < 0) {
            throw new DomainRuleException("RESERVE_BELOW_PAID",
                    "Reserve cannot be lower than the amount already paid (" + paidAmount + ").");
        }
        this.reserveAmount = newReserve;
        this.lastActivityAt = now;
    }

    public void assignTo(Adjuster adjuster, Instant now) {
        this.assignedAdjuster = adjuster;
        this.lastActivityAt = now;
    }

    /** Outstanding liability: what we may still have to pay. Zero once the claim is no longer open. */
    public BigDecimal outstandingExposure() {
        if (!status.isOpen()) return BigDecimal.ZERO;
        BigDecimal outstanding = reserveAmount.subtract(paidAmount);
        return outstanding.signum() < 0 ? BigDecimal.ZERO : outstanding;
    }

    public Long getId() { return id; }
    public String getClaimNumber() { return claimNumber; }
    public Policy getPolicy() { return policy; }
    public Claimant getClaimant() { return claimant; }
    public Adjuster getAssignedAdjuster() { return assignedAdjuster; }
    public ClaimType getType() { return type; }
    public String getMarket() { return market; }
    public String getCurrency() { return currency; }
    public ClaimStatus getStatus() { return status; }
    public Priority getPriority() { return priority; }
    public LocalDate getLossDate() { return lossDate; }
    public String getLossLocation() { return lossLocation; }
    public String getDescription() { return description; }
    public BigDecimal getReserveAmount() { return reserveAmount; }
    public BigDecimal getPaidAmount() { return paidAmount; }
    public Instant getReportedAt() { return reportedAt; }
    public Instant getLastActivityAt() { return lastActivityAt; }
    public Long getVersion() { return version; }
}
