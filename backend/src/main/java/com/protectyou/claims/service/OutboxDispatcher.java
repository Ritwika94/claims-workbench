package com.protectyou.claims.service;

import com.protectyou.claims.config.AppProperties;
import com.protectyou.claims.domain.*;
import com.protectyou.claims.repo.*;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Delivers queued messages. The partner call happens OUTSIDE any DB transaction (we never hold a connection
 * across a slow network call). A "lease" on the row (nextAttemptAt in the future while SENDING) makes a crash
 * mid-send self-healing: the row becomes due again when the lease expires. Assumes a single instance; with
 * several, claim rows with SELECT ... FOR UPDATE SKIP LOCKED (documented in the README).
 */
@Component
public class OutboxDispatcher {
    private static final Logger log = LoggerFactory.getLogger(OutboxDispatcher.class);
    private static final Duration LEASE = Duration.ofMinutes(2);

    private final ClaimMessageRepository messages;
    private final RepairerRepository repairers;
    private final ClaimRepository claims;
    private final ClaimEventRepository events;
    private final RepairerGateway gateway;
    private final AppProperties props;
    private final Clock clock;
    private final TransactionTemplate tx;

    public OutboxDispatcher(ClaimMessageRepository messages, RepairerRepository repairers, ClaimRepository claims,
                            ClaimEventRepository events, RepairerGateway gateway, AppProperties props, Clock clock,
                            PlatformTransactionManager txm) {
        this.messages = messages; this.repairers = repairers; this.claims = claims; this.events = events;
        this.gateway = gateway; this.props = props; this.clock = clock; this.tx = new TransactionTemplate(txm);
    }

    @Scheduled(fixedDelayString = "${app.outbox.poll-interval-ms}")
    public void poll() {
        if (!props.outbox().enabled()) return;
        try {
            dispatchDue();
        } catch (RuntimeException e) {
            log.warn("Outbox poll failed; will retry on next tick", e);
        }
    }

    /** Public so tests can drive it deterministically. Returns the number of messages processed. */
    public int dispatchDue() {
        List<Long> due = tx.execute(s -> messages.findDueIds(
                EnumSet.of(MessageStatus.QUEUED, MessageStatus.SENDING), clock.instant(), PageRequest.of(0, 20)));
        if (due == null) return 0;
        for (Long id : due) process(id);
        return due.size();
    }

    private record Work(Long messageId, Long claimId, Long repairerId, String body, String claimNumber, int attempts) {}

    private void process(Long id) {
        Work work = tx.execute(s -> {
            ClaimMessage m = messages.findById(id).orElse(null);
            Instant now = clock.instant();
            if (m == null || (m.getStatus() != MessageStatus.QUEUED && m.getStatus() != MessageStatus.SENDING)
                    || m.getNextAttemptAt().isAfter(now)) {
                return null;   // someone else got it, or not due any more
            }
            m.markSending(now.plus(LEASE));
            String number = claims.findById(m.getClaimId()).map(Claim::getClaimNumber).orElse("?");
            return new Work(m.getId(), m.getClaimId(), m.getRepairerId(), m.getBody(), number, m.getAttempts());
        });
        if (work == null) return;

        String error = null;
        try {
            Repairer repairer = repairers.findById(work.repairerId()).orElseThrow();
            gateway.deliver(repairer, work.claimNumber(), work.body());
        } catch (Exception e) {
            error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        }

        final String err = error;
        tx.executeWithoutResult(s -> {
            ClaimMessage m = messages.findById(work.messageId()).orElseThrow();
            Instant now = clock.instant();
            String repairerName = repairers.findById(m.getRepairerId()).map(Repairer::getName).orElse("repairer");
            if (err == null) {
                m.markSent(now);
                events.save(new ClaimEvent(work.claimId(), EventType.MESSAGE_SENT, "system", null, null,
                        "Message to " + repairerName + " delivered", now));
            } else {
                boolean giveUp = work.attempts() >= props.outbox().maxAttempts();
                long backoff = props.outbox().baseBackoffSeconds() * (1L << Math.min(work.attempts() - 1, 10));
                m.markAttemptFailed(err, now.plusSeconds(backoff), giveUp);
                if (giveUp) {
                    events.save(new ClaimEvent(work.claimId(), EventType.MESSAGE_FAILED, "system", null, null,
                            "Message to " + repairerName + " failed after " + work.attempts() + " attempts: " + err, now));
                }
            }
        });
    }
}
