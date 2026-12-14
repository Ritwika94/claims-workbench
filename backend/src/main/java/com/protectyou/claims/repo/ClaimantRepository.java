package com.protectyou.claims.repo;

import com.protectyou.claims.domain.Claimant;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClaimantRepository extends JpaRepository<Claimant, Long> {}
