package com.protectyou.claims.service;

import com.protectyou.claims.domain.Adjuster;
import com.protectyou.claims.repo.AdjusterRepository;
import org.springframework.stereotype.Service;

/**
 * Resolves "who is acting". There is deliberately no authentication in this exercise (see README, known gaps):
 * the UI sends an {@code X-Adjuster-Id} header and the backend treats it as the authenticated principal, so
 * swapping in real SSO/JWT later only changes this class.
 */
@Service
public class ActorService {
    private final AdjusterRepository adjusters;

    public ActorService(AdjusterRepository adjusters) { this.adjusters = adjusters; }

    public Adjuster require(Long adjusterId) {
        if (adjusterId == null) {
            throw new Exceptions.BadRequestException("ACTOR_REQUIRED", "The X-Adjuster-Id header is required.");
        }
        return adjusters.findById(adjusterId)
                .orElseThrow(() -> new Exceptions.ForbiddenException("UNKNOWN_ACTOR", "Unknown adjuster " + adjusterId + "."));
    }
}
