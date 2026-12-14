package com.protectyou.claims.service;

import com.protectyou.claims.config.AppProperties;
import com.protectyou.claims.domain.ClaimStatus;
import com.protectyou.claims.repo.ClaimRepository;
import com.protectyou.claims.web.Dtos.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Outstanding liability = sum(max(reserve - paid, 0)) over OPEN claims. Reserved amounts are in the claim's
 * (market) currency and are never summed across currencies — there is no FX source in scope — so exposure is
 * always reported per currency.
 */
@Service
public class ExposureService {
    private final ClaimRepository claims;
    private final AppProperties props;
    private final Clock clock;

    public ExposureService(ClaimRepository claims, AppProperties props, Clock clock) {
        this.claims = claims; this.props = props; this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Dashboard dashboard(Long adjusterId) {
        Instant now = clock.instant();
        List<Object[]> rows = adjusterId == null
                ? claims.aggregate(ClaimStatus.OPEN)
                : claims.aggregateForAdjuster(ClaimStatus.OPEN, adjusterId);

        Map<ClaimStatus, Long> byStatus = new EnumMap<>(ClaimStatus.class);
        for (ClaimStatus s : ClaimStatus.OPEN) byStatus.put(s, 0L);
        Map<String, long[]> counts = new TreeMap<>();
        Map<String, BigDecimal[]> sums = new TreeMap<>();
        Map<String, BigDecimal> byType = new TreeMap<>();
        long open = 0;

        for (Object[] r : rows) {
            String currency = (String) r[0];
            ClaimStatus status = (ClaimStatus) r[1];
            Object type = r[2];
            long n = ((Number) r[3]).longValue();
            BigDecimal reserve = (BigDecimal) r[4];
            BigDecimal paid = (BigDecimal) r[5];
            byStatus.merge(status, n, Long::sum);
            open += n;
            counts.computeIfAbsent(currency, k -> new long[1])[0] += n;
            BigDecimal[] s = sums.computeIfAbsent(currency, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            BigDecimal outstanding = reserve.subtract(paid).max(BigDecimal.ZERO);
            s[0] = s[0].add(reserve); s[1] = s[1].add(paid); s[2] = s[2].add(outstanding);
            byType.merge(type + "|" + currency, outstanding, BigDecimal::add);
        }

        List<ExposureLine> exposure = new ArrayList<>();
        for (Map.Entry<String, BigDecimal[]> e : sums.entrySet()) {
            BigDecimal[] s = e.getValue();
            exposure.add(new ExposureLine(e.getKey(), counts.get(e.getKey())[0], s[0], s[1], s[2]));
        }
        List<ExposureBreakdown> breakdown = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> e : byType.entrySet()) {
            String[] parts = e.getKey().split("\\|");
            breakdown.add(new ExposureBreakdown(parts[0], parts[1], e.getValue()));
        }

        var criteria = new ClaimSpecifications.Criteria(null, null, null, adjusterId, false, null, null, true);
        long attention = claims.count(ClaimSpecifications.from(criteria, props, now));
        return new Dashboard(adjusterId == null ? "ALL" : "MINE", open, attention, byStatus, exposure, breakdown, now);
    }
}
