package com.protectyou.claims.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "claim_event")
public class ClaimEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "claim_id")
    private Long claimId;
    @Enumerated(EnumType.STRING)
    private EventType type;
    private String actor;
    @Enumerated(EnumType.STRING)
    @Column(name = "from_status")
    private ClaimStatus fromStatus;
    @Enumerated(EnumType.STRING)
    @Column(name = "to_status")
    private ClaimStatus toStatus;
    private String detail;
    @Column(name = "created_at")
    private Instant createdAt;

    protected ClaimEvent() {}

    public ClaimEvent(Long claimId, EventType type, String actor, ClaimStatus from, ClaimStatus to,
                      String detail, Instant createdAt) {
        this.claimId = claimId; this.type = type; this.actor = actor; this.fromStatus = from;
        this.toStatus = to; this.detail = detail; this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public Long getClaimId() { return claimId; }
    public EventType getType() { return type; }
    public String getActor() { return actor; }
    public ClaimStatus getFromStatus() { return fromStatus; }
    public ClaimStatus getToStatus() { return toStatus; }
    public String getDetail() { return detail; }
    public Instant getCreatedAt() { return createdAt; }
}
