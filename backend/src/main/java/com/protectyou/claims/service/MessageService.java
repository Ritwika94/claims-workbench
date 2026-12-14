package com.protectyou.claims.service;

import com.protectyou.claims.domain.*;
import com.protectyou.claims.repo.*;
import com.protectyou.claims.service.Exceptions.*;
import com.protectyou.claims.web.Dtos.MessageDto;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Accepting a message is synchronous and fast (one local transaction: outbox row + audit event). Delivery to
 * the partner is asynchronous (OutboxDispatcher), so a slow or down partner never blocks the adjuster.
 */
@Service
public class MessageService {
    private final ClaimRepository claims;
    private final RepairerRepository repairers;
    private final ClaimMessageRepository messages;
    private final ClaimEventRepository events;
    private final ClaimMapper mapper;
    private final Clock clock;

    public MessageService(ClaimRepository claims, RepairerRepository repairers, ClaimMessageRepository messages,
                          ClaimEventRepository events, ClaimMapper mapper, Clock clock) {
        this.claims = claims; this.repairers = repairers; this.messages = messages; this.events = events;
        this.mapper = mapper; this.clock = clock;
    }

    @Transactional
    public MessageDto queue(Long claimId, Long repairerId, String body, String idempotencyKey, Adjuster actor) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 80) {
            throw new BadRequestException("IDEMPOTENCY_KEY_REQUIRED", "An Idempotency-Key header (max 80 chars) is required.");
        }
        Optional<ClaimMessage> existing = messages.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            ClaimMessage m = existing.get();
            if (!m.getClaimId().equals(claimId)) {
                throw new BadRequestException("IDEMPOTENCY_KEY_REUSED", "That Idempotency-Key was used for a different claim.");
            }
            return mapper.message(m, repairerName(m.getRepairerId()));   // replay: same answer, no duplicate
        }
        Claim claim = claims.findById(claimId).orElseThrow(() -> new NotFoundException("Claim " + claimId + " not found."));
        if (!claim.getStatus().isOpen()) {
            throw new DomainRuleException("CLAIM_NOT_OPEN", "Messages can only be sent on an open claim.");
        }
        Repairer repairer = repairers.findById(repairerId)
                .orElseThrow(() -> new NotFoundException("Repairer " + repairerId + " not found."));
        if (!repairer.getMarket().equals(claim.getMarket()) || repairer.getKind() != claim.getType()) {
            throw new DomainRuleException("REPAIRER_NOT_ELIGIBLE",
                    repairer.getName() + " does not service " + claim.getType() + " claims in " + claim.getMarket() + ".");
        }
        Instant now = clock.instant();
        ClaimMessage m = messages.save(new ClaimMessage(claimId, repairerId, body.trim(), actor.getName(), idempotencyKey, now));
        events.save(new ClaimEvent(claimId, EventType.MESSAGE_QUEUED, actor.getName(), null, null,
                "Message to " + repairer.getName() + " queued", now));
        claims.touch(claimId, now);
        return mapper.message(m, repairer.getName());
    }

    @Transactional
    public MessageDto retry(Long claimId, Long messageId) {
        ClaimMessage m = messages.findById(messageId)
                .orElseThrow(() -> new NotFoundException("Message " + messageId + " not found."));
        if (!m.getClaimId().equals(claimId)) throw new NotFoundException("Message " + messageId + " not found.");
        if (m.getStatus() != MessageStatus.FAILED) {
            throw new DomainRuleException("NOT_RETRYABLE", "Only failed messages can be retried.");
        }
        m.requeue(clock.instant());
        return mapper.message(m, repairerName(m.getRepairerId()));
    }

    private String repairerName(Long id) {
        return repairers.findById(id).map(Repairer::getName).orElse("Unknown");
    }
}
