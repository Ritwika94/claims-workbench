package com.protectyou.claims;

import static org.junit.jupiter.api.Assertions.*;

import com.protectyou.claims.domain.*;
import com.protectyou.claims.repo.*;
import com.protectyou.claims.service.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.TestPropertySource;

/** A partner gateway that always fails: proves retry/backoff, give-up, and manual re-queue. */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:outboxtest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "app.outbox.enabled=false", "app.outbox.max-attempts=2", "app.outbox.base-backoff-seconds=0",
        "app.seed-demo-data=false"})
class OutboxRetryTest {
    @TestConfiguration
    static class Failing {
        @Bean @Primary
        RepairerGateway failingGateway() {
            return (repairer, claimNumber, body) -> { throw new RepairerGateway.RepairerGatewayException("partner down"); };
        }
    }

    @Autowired OutboxDispatcher dispatcher;
    @Autowired MessageService messageService;
    @Autowired ClaimMessageRepository messages;
    @Autowired AdjusterRepository adjusters;
    @Autowired PolicyRepository policies;
    @Autowired RepairerRepository repairers;
    @Autowired ClaimService claimService;

    @Test
    void failedDeliveryRetriesThenGivesUpThenCanBeRequeued() {
        Adjuster a = adjusters.save(new Adjuster("A", "a@o.example", "SG", new BigDecimal("1000000")));
        policies.save(new Policy("POL-O-1", "H", ClaimType.MOTOR, "SG", "SGD", new BigDecimal("1000"), new BigDecimal("1"),
                LocalDate.now().minusMonths(1), LocalDate.now().plusMonths(11)));
        Repairer r = repairers.save(new Repairer("G", "g@o.example", "SG", ClaimType.MOTOR));
        var created = claimService.create(new com.protectyou.claims.web.Dtos.CreateClaimRequest("POL-O-1", "Jane", null, null,
                ClaimType.MOTOR, LocalDate.now().minusDays(1), "x", "Rear-ended at traffic lights", null), a);
        long claimId = created.summary().id();

        String key = UUID.randomUUID().toString();
        messageService.queue(claimId, r.getId(), "hello", key, a);

        dispatcher.dispatchDue();   // attempt 1 fails -> back to QUEUED
        ClaimMessage m = messages.findByIdempotencyKey(key).orElseThrow();
        assertEquals(MessageStatus.QUEUED, m.getStatus());
        assertEquals(1, m.getAttempts());
        assertEquals("partner down", m.getLastError());

        dispatcher.dispatchDue();   // attempt 2 fails -> max attempts reached -> FAILED
        m = messages.findByIdempotencyKey(key).orElseThrow();
        assertEquals(MessageStatus.FAILED, m.getStatus());

        messageService.retry(claimId, m.getId());
        assertEquals(MessageStatus.QUEUED, messages.findById(m.getId()).orElseThrow().getStatus());
    }
}
