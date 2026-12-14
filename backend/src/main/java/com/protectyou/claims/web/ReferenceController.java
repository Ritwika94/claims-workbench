package com.protectyou.claims.web;

import com.protectyou.claims.repo.AdjusterRepository;
import com.protectyou.claims.repo.RepairerRepository;
import com.protectyou.claims.service.ExposureService;
import com.protectyou.claims.web.Dtos.*;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class ReferenceController {
    private final AdjusterRepository adjusters;
    private final RepairerRepository repairers;
    private final ExposureService exposure;

    public ReferenceController(AdjusterRepository adjusters, RepairerRepository repairers, ExposureService exposure) {
        this.adjusters = adjusters; this.repairers = repairers; this.exposure = exposure;
    }

    @GetMapping("/adjusters")
    public List<AdjusterDto> adjusters() {
        return adjusters.findAll().stream()
                .map(a -> new AdjusterDto(a.getId(), a.getName(), a.getEmail(), a.getMarket(), a.getAuthorityLimit()))
                .toList();
    }

    @GetMapping("/repairers")
    public List<RepairerDto> repairers(@RequestParam(required = false) String market) {
        var list = (market == null || market.isBlank()) ? repairers.findAll() : repairers.findByMarketOrderByName(market);
        return list.stream().map(r -> new RepairerDto(r.getId(), r.getName(), r.getEmail(), r.getMarket(), r.getKind())).toList();
    }

    /** adjusterId omitted = whole portfolio; present = that adjuster's caseload. */
    @GetMapping("/dashboard")
    public Dashboard dashboard(@RequestParam(required = false) Long adjusterId) {
        return exposure.dashboard(adjusterId);
    }
}
