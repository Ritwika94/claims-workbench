package com.protectyou.claims.repo;

import com.protectyou.claims.domain.Claim;
import com.protectyou.claims.domain.ClaimStatus;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.query.Param;

public interface ClaimRepository extends JpaRepository<Claim, Long>, JpaSpecificationExecutor<Claim> {

    @Override
    @EntityGraph(attributePaths = {"claimant", "policy", "assignedAdjuster"})
    Page<Claim> findAll(Specification<Claim> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"claimant", "policy", "assignedAdjuster"})
    Optional<Claim> findWithDetailsById(Long id);

    /**
     * Bumps last-activity without touching {@code version}: appending a note, document or message is
     * commutative and must not make another adjuster's in-flight edit look stale.
     */
    @Modifying(clearAutomatically = false, flushAutomatically = true)
    @Query("update Claim c set c.lastActivityAt = :now where c.id = :id")
    int touch(@Param("id") Long id, @Param("now") Instant now);

    @Query(value = "select nextval('claim_number_seq')", nativeQuery = true)
    long nextClaimSequence();

    /** Rows: currency, status, type, count, sum(reserve), sum(paid). Portfolio-wide. */
    @Query("select c.currency, c.status, c.type, count(c), coalesce(sum(c.reserveAmount), 0), coalesce(sum(c.paidAmount), 0) "
            + "from Claim c where c.status in :statuses group by c.currency, c.status, c.type")
    List<Object[]> aggregate(@Param("statuses") Collection<ClaimStatus> statuses);

    /** Same, scoped to one adjuster's caseload. */
    @Query("select c.currency, c.status, c.type, count(c), coalesce(sum(c.reserveAmount), 0), coalesce(sum(c.paidAmount), 0) "
            + "from Claim c where c.status in :statuses and c.assignedAdjuster.id = :adjusterId "
            + "group by c.currency, c.status, c.type")
    List<Object[]> aggregateForAdjuster(@Param("statuses") Collection<ClaimStatus> statuses,
                                        @Param("adjusterId") Long adjusterId);
}
