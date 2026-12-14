package com.protectyou.claims.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** Outbound message to a partner repairer; doubles as the transactional-outbox row. */
@Entity
@Table(name = "claim_message")
public class ClaimMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "claim_id")
    private Long claimId;
    @Column(name = "repairer_id")
    private Long repairerId;
    private String body;
    @Enumerated(EnumType.STRING)
    private MessageStatus status;
    private int attempts;
    @Column(name = "last_error")
    private String lastError;
    @Column(name = "next_attempt_at")
    private Instant nextAttemptAt;
    @Column(name = "created_by")
    private String createdBy;
    @Column(name = "created_at")
    private Instant createdAt;
    @Column(name = "sent_at")
    private Instant sentAt;
    @Column(name = "idempotency_key")
    private String idempotencyKey;

    protected ClaimMessage() {}

    public ClaimMessage(Long claimId, Long repairerId, String body, String createdBy, String idempotencyKey, Instant now) {
        this.claimId = claimId; this.repairerId = repairerId; this.body = body; this.createdBy = createdBy;
        this.idempotencyKey = idempotencyKey; this.createdAt = now;
        this.status = MessageStatus.QUEUED; this.nextAttemptAt = now;
    }

    /** Takes a lease: if the process dies mid-send, the row becomes due again once the lease expires. */
    public void markSending(Instant leaseUntil) {
        this.status = MessageStatus.SENDING; this.attempts++; this.nextAttemptAt = leaseUntil;
    }

    public void markSent(Instant now) {
        this.status = MessageStatus.SENT; this.sentAt = now; this.lastError = null;
    }

    public void markAttemptFailed(String error, Instant nextAttempt, boolean giveUp) {
        this.lastError = error == null ? "Unknown error" : (error.length() > 480 ? error.substring(0, 480) : error);
        if (giveUp) {
            this.status = MessageStatus.FAILED;
        } else {
            this.status = MessageStatus.QUEUED;
            this.nextAttemptAt = nextAttempt;
        }
    }

    /** Manual retry by the adjuster after the message exhausted its automatic attempts. */
    public void requeue(Instant now) {
        this.status = MessageStatus.QUEUED; this.attempts = 0; this.nextAttemptAt = now;
    }

    public Long getId() { return id; }
    public Long getClaimId() { return claimId; }
    public Long getRepairerId() { return repairerId; }
    public String getBody() { return body; }
    public MessageStatus getStatus() { return status; }
    public int getAttempts() { return attempts; }
    public String getLastError() { return lastError; }
    public Instant getNextAttemptAt() { return nextAttemptAt; }
    public String getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getSentAt() { return sentAt; }
    public String getIdempotencyKey() { return idempotencyKey; }
}
