package com.protectyou.claims.web;

import com.protectyou.claims.domain.*;
import com.protectyou.claims.service.*;
import com.protectyou.claims.web.Dtos.*;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/claims")
public class ClaimController {
    private static final String ACTOR = "X-Adjuster-Id";
    /** API sort keys → entity properties. Whitelisted so clients cannot sort on arbitrary columns. */
    private static final Map<String, String> SORTS = Map.of(
            "lastActivityAt", "lastActivityAt", "reportedAt", "reportedAt",
            "reserveAmount", "reserveAmount", "claimNumber", "claimNumber");

    private final ClaimService service;
    private final ActorService actors;

    public ClaimController(ClaimService service, ActorService actors) {
        this.service = service; this.actors = actors;
    }

    @GetMapping
    public PageDto<ClaimSummary> list(
            @RequestParam(required = false) Set<ClaimStatus> status,
            @RequestParam(required = false) ClaimType type,
            @RequestParam(required = false) String market,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(defaultValue = "false") boolean unassigned,
            @RequestParam(required = false) Priority priority,
            @RequestParam(required = false, name = "q") String query,
            @RequestParam(defaultValue = "false") boolean attention,
            @RequestParam(defaultValue = "lastActivityAt") String sort,
            @RequestParam(defaultValue = "desc") String dir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        String property = SORTS.getOrDefault(sort, "lastActivityAt");
        Sort.Direction direction = "asc".equalsIgnoreCase(dir) ? Sort.Direction.ASC : Sort.Direction.DESC;
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(direction, property).and(Sort.by(Sort.Direction.DESC, "id")));
        var criteria = new ClaimSpecifications.Criteria(status, type, market, assigneeId, unassigned, priority, query, attention);
        return service.search(criteria, pageable);
    }

    @GetMapping("/{id}")
    public ClaimDetail get(@PathVariable Long id) { return service.get(id); }

    @PostMapping
    public ResponseEntity<ClaimDetail> create(@RequestHeader(value = ACTOR, required = false) Long actorId,
                                              @Valid @RequestBody CreateClaimRequest req) {
        ClaimDetail created = service.create(req, actors.require(actorId));
        return ResponseEntity.created(URI.create("/api/claims/" + created.summary().id())).body(created);
    }

    @PostMapping("/{id}/transition")
    public ClaimDetail transition(@PathVariable Long id, @RequestHeader(value = ACTOR, required = false) Long actorId,
                                  @Valid @RequestBody TransitionRequest req) {
        return service.transition(id, req, actors.require(actorId));
    }

    @PutMapping("/{id}/reserve")
    public ClaimDetail reserve(@PathVariable Long id, @RequestHeader(value = ACTOR, required = false) Long actorId,
                               @Valid @RequestBody ReserveRequest req) {
        return service.changeReserve(id, req, actors.require(actorId));
    }

    @PutMapping("/{id}/assignment")
    public ClaimDetail assign(@PathVariable Long id, @RequestHeader(value = ACTOR, required = false) Long actorId,
                              @Valid @RequestBody AssignRequest req) {
        return service.assign(id, req, actors.require(actorId));
    }

    @PostMapping("/{id}/notes")
    public ClaimDetail note(@PathVariable Long id, @RequestHeader(value = ACTOR, required = false) Long actorId,
                            @Valid @RequestBody NoteRequest req) {
        return service.addNote(id, req, actors.require(actorId));
    }
}
