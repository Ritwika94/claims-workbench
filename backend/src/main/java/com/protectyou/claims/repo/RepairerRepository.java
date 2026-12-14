package com.protectyou.claims.repo;

import com.protectyou.claims.domain.Repairer;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RepairerRepository extends JpaRepository<Repairer, Long> {
    List<Repairer> findByMarketOrderByName(String market);
}
