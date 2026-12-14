package com.protectyou.claims.repo;

import com.protectyou.claims.domain.ClaimEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClaimEventRepository extends JpaRepository<ClaimEvent, Long> {
    List<ClaimEvent> findByClaimIdOrderByCreatedAtDescIdDesc(Long claimId);
}
