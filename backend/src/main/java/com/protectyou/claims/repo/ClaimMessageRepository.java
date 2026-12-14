package com.protectyou.claims.repo;

import com.protectyou.claims.domain.ClaimMessage;
import com.protectyou.claims.domain.MessageStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ClaimMessageRepository extends JpaRepository<ClaimMessage, Long> {
    List<ClaimMessage> findByClaimIdOrderByCreatedAtDescIdDesc(Long claimId);

    Optional<ClaimMessage> findByIdempotencyKey(String idempotencyKey);

    /** QUEUED rows whose retry time has come, plus SENDING rows whose lease expired (crashed worker). */
    @Query("select m.id from ClaimMessage m where m.status in :statuses and m.nextAttemptAt <= :now order by m.nextAttemptAt asc")
    List<Long> findDueIds(@Param("statuses") Collection<MessageStatus> statuses, @Param("now") Instant now, Pageable page);
}
