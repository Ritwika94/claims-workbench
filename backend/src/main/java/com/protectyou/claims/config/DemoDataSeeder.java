package com.protectyou.claims.config;

import com.protectyou.claims.domain.*;
import com.protectyou.claims.repo.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Seeds a realistic, deterministic caseload across six markets on first start (empty database only). */
@Component
public class DemoDataSeeder implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    /** market → {currency, magnitude factor so reserves look plausible in local currency} */
    private static final String[][] MARKETS = {
            {"SG", "SGD", "1"}, {"HK", "HKD", "6"}, {"AU", "AUD", "1"},
            {"MY", "MYR", "3"}, {"TH", "THB", "25"}, {"ID", "IDR", "11000"}};
    private static final String[] NAMES = {"Wei Ling Tan", "Arjun Mehta", "Siti Nurhaliza", "Mark Thompson", "Pimchanok Srisai",
            "Budi Santoso", "Chloe Wong", "Daniel Lim", "Emma Clarke", "Farhan Ismail", "Grace Lee", "Hendra Wijaya",
            "Isabella Rossi", "Jun Kai Ng", "Kanya Chaiyaporn", "Liam O'Connor", "Mei Chen", "Nur Aisyah", "Oliver Grant",
            "Putri Ayu", "Qian Hui Lau", "Rajesh Kumar", "Sophie Martin", "Tariq Hassan", "Uma Devi"};
    private static final String[] MOTOR = {"Rear-ended at traffic lights; bumper and boot damage.",
            "Side-swipe while changing lanes on the expressway; driver door dented.",
            "Windscreen cracked by debris; vehicle otherwise undamaged.",
            "Vehicle struck while parked overnight; hit-and-run suspected.",
            "Collision at junction with third party; both vehicles towed.",
            "Flood damage to engine bay after heavy rain in basement car park."};
    private static final String[] PROPERTY = {"Burst water pipe in kitchen caused ceiling and flooring damage.",
            "Storm damage to roof tiles with water ingress into the bedroom.",
            "Break-in; rear door forced and electronics stolen.",
            "Electrical short caused fire damage to living room wall.",
            "Neighbour's air-conditioner leak damaged the bedroom ceiling.",
            "Lightning surge damaged appliances and home network equipment."};

    private final AdjusterRepository adjusters;
    private final RepairerRepository repairers;
    private final PolicyRepository policies;
    private final ClaimantRepository claimants;
    private final ClaimRepository claims;
    private final ClaimEventRepository events;
    private final ClaimMessageRepository messages;
    private final AppProperties props;
    private final Clock clock;

    public DemoDataSeeder(AdjusterRepository adjusters, RepairerRepository repairers, PolicyRepository policies,
                          ClaimantRepository claimants, ClaimRepository claims, ClaimEventRepository events,
                          ClaimMessageRepository messages, AppProperties props, Clock clock) {
        this.adjusters = adjusters; this.repairers = repairers; this.policies = policies; this.claimants = claimants;
        this.claims = claims; this.events = events; this.messages = messages; this.props = props; this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!props.seedDemoData() || adjusters.count() > 0) return;
        Random rnd = new Random(42);
        Instant now = clock.instant();

        List<Adjuster> staff = new ArrayList<>();
        staff.add(adjusters.save(new Adjuster("Priya Raman", "priya.raman@protectyou.example", "SG", bd(100000))));
        staff.add(adjusters.save(new Adjuster("Marcus Chen", "marcus.chen@protectyou.example", "HK", bd(500000))));
        staff.add(adjusters.save(new Adjuster("Sarah Whitfield", "sarah.whitfield@protectyou.example", "AU", bd(250000))));
        staff.add(adjusters.save(new Adjuster("Nattapong Boonmee", "nattapong.b@protectyou.example", "TH", bd(2500000))));
        staff.add(adjusters.save(new Adjuster("Dewi Lestari", "dewi.lestari@protectyou.example", "ID", bd(1000000000))));

        Map<String, List<Repairer>> byMarketKind = new HashMap<>();
        for (String[] m : MARKETS) {
            for (ClaimType kind : ClaimType.values()) {
                for (int i = 1; i <= 2; i++) {
                    String name = m[0] + (kind == ClaimType.MOTOR ? " AutoWorks " : " HomeFix ") + i;
                    Repairer r = repairers.save(new Repairer(name, name.toLowerCase().replace(' ', '.') + "@partners.example", m[0], kind));
                    byMarketKind.computeIfAbsent(m[0] + kind, k -> new ArrayList<>()).add(r);
                }
            }
        }

        int policyNo = 1;
        for (int i = 0; i < 40; i++) {
            String[] mk = MARKETS[i % MARKETS.length];
            ClaimType type = rnd.nextBoolean() ? ClaimType.MOTOR : ClaimType.PROPERTY;
            double factor = Double.parseDouble(mk[2]);
            LocalDate start = LocalDate.ofInstant(now, ZoneOffset.UTC).minusMonths(2 + rnd.nextInt(8));
            String name = NAMES[i % NAMES.length];
            Policy policy = policies.save(new Policy(
                    String.format("POL-%s-%05d", mk[0], policyNo++), name, type, mk[0], mk[1],
                    bd(Math.round((type == ClaimType.MOTOR ? 80000 : 400000) * factor)),
                    bd(Math.round(500 * factor)), start, start.plusYears(1)));
            Claimant claimant = claimants.save(new Claimant(name,
                    name.toLowerCase().replaceAll("[^a-z]", ".") + "@example.com", "+65 9" + (1000000 + rnd.nextInt(8999999))));

            long ageHours = 6L + rnd.nextInt(24 * 40);
            Instant reported = now.minus(Duration.ofHours(ageHours));
            LocalDate loss = LocalDate.ofInstant(reported, ZoneOffset.UTC).minusDays(rnd.nextInt(4));
            if (loss.isBefore(start)) loss = start;
            Priority priority = Priority.values()[rnd.nextInt(10) < 6 ? 1 : rnd.nextInt(4)];
            String desc = (type == ClaimType.MOTOR ? MOTOR : PROPERTY)[rnd.nextInt(6)];

            Claim claim = new Claim(String.format("CLM-%d-%06d", reported.atZone(ZoneOffset.UTC).getYear(), claims.nextClaimSequence()),
                    policy, claimant, type, priority, loss, "Reported by phone", desc, reported);
            boolean unassigned = rnd.nextInt(7) == 0;
            List<Adjuster> local = staff.stream().filter(a -> a.getMarket().equals(mk[0])).toList();
            Adjuster owner = unassigned ? null : (local.isEmpty() ? staff.get(rnd.nextInt(staff.size())) : local.get(0));
            if (owner != null) claim.assignTo(owner, reported);
            claim = claims.save(claim);
            events.save(new ClaimEvent(claim.getId(), EventType.CLAIM_CREATED, "system", null, ClaimStatus.NEW,
                    "Claim registered against policy " + policy.getPolicyNumber(), reported));

            // Walk the claim through the real state machine to a target status.
            ClaimStatus[] path = pathFor(rnd);
            Instant t = reported;
            BigDecimal reserve = bd(Math.round((2000 + rnd.nextInt(30000)) * factor));
            ClaimStatus current = ClaimStatus.NEW;
            for (ClaimStatus next : path) {
                long maxStep = Math.max(1, Duration.between(t, now).toHours());
                t = t.plus(Duration.ofHours(1 + rnd.nextInt((int) Math.min(maxStep, 72))));
                if (t.isAfter(now)) t = now;
                if (next != ClaimStatus.DENIED && next != ClaimStatus.PENDING_INFO && next != ClaimStatus.UNDER_REVIEW
                        && claim.getReserveAmount().signum() == 0) {
                    claim.changeReserve(reserve, t);
                    events.save(new ClaimEvent(claim.getId(), EventType.RESERVE_CHANGED, ownerName(owner), null, null,
                            "Reserve 0.00 → " + reserve + " " + claim.getCurrency() + ". Initial estimate", t));
                }
                BigDecimal settle = next == ClaimStatus.SETTLED ? claim.getReserveAmount().multiply(new BigDecimal("0.9")).setScale(2, java.math.RoundingMode.HALF_UP) : null;
                claim.transitionTo(next, settle, t);
                events.save(new ClaimEvent(claim.getId(), EventType.STATUS_CHANGED, ownerName(owner), current, next,
                        next == ClaimStatus.DENIED ? "Outside policy terms" : null, t));
                current = next;
            }
            if (claim.getStatus() == ClaimStatus.UNDER_REVIEW && rnd.nextInt(3) == 0) {
                claim.changeReserve(reserve, t);   // leave some claims with a reserve, some without
            }
            claims.save(claim);

            if (claim.getStatus().isOpen() && claim.getStatus() != ClaimStatus.NEW && rnd.nextInt(3) == 0) {
                List<Repairer> options = byMarketKind.get(mk[0] + type);
                Repairer r = options.get(rnd.nextInt(options.size()));
                ClaimMessage m = new ClaimMessage(claim.getId(), r.getId(),
                        "Please provide a repair estimate for claim " + claim.getClaimNumber() + ".",
                        ownerName(owner), UUID.randomUUID().toString(), t);
                m.markSending(t);
                m.markSent(t);
                messages.save(m);
                events.save(new ClaimEvent(claim.getId(), EventType.MESSAGE_SENT, "system", null, null,
                        "Message to " + r.getName() + " delivered", t));
            }
        }
        log.info("Seeded demo data: {} adjusters, {} claims", adjusters.count(), claims.count());
    }

    private static ClaimStatus[] pathFor(Random rnd) {
        return switch (rnd.nextInt(9)) {
            case 0 -> new ClaimStatus[]{};
            case 1 -> new ClaimStatus[]{ClaimStatus.UNDER_REVIEW};
            case 2 -> new ClaimStatus[]{ClaimStatus.UNDER_REVIEW, ClaimStatus.PENDING_INFO};
            case 3 -> new ClaimStatus[]{ClaimStatus.UNDER_REVIEW, ClaimStatus.INVESTIGATION};
            case 4 -> new ClaimStatus[]{ClaimStatus.UNDER_REVIEW, ClaimStatus.INVESTIGATION, ClaimStatus.APPROVED};
            case 5 -> new ClaimStatus[]{ClaimStatus.UNDER_REVIEW, ClaimStatus.APPROVED};
            case 6 -> new ClaimStatus[]{ClaimStatus.UNDER_REVIEW, ClaimStatus.APPROVED, ClaimStatus.SETTLED};
            case 7 -> new ClaimStatus[]{ClaimStatus.UNDER_REVIEW, ClaimStatus.DENIED};
            default -> new ClaimStatus[]{ClaimStatus.UNDER_REVIEW, ClaimStatus.APPROVED, ClaimStatus.SETTLED, ClaimStatus.CLOSED};
        };
    }

    private static String ownerName(Adjuster a) { return a == null ? "system" : a.getName(); }

    private static BigDecimal bd(long v) { return BigDecimal.valueOf(v).setScale(2); }
}
