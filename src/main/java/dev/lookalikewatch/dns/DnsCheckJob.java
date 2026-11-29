package dev.lookalikewatch.dns;

import dev.lookalikewatch.alert.AlertService;
import dev.lookalikewatch.brand.Brand;
import dev.lookalikewatch.brand.BrandRepository;
import dev.lookalikewatch.candidate.Candidate;
import dev.lookalikewatch.candidate.CandidateRepository;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Resolves every stored candidate, records an observation, and raises alerts on transitions. */
@Component
public class DnsCheckJob {

    private static final Logger log = LoggerFactory.getLogger(DnsCheckJob.class);

    public record Summary(int checked, int resolving, int inconclusive, int alerts) {
    }

    private final BrandRepository brands;
    private final CandidateRepository candidates;
    private final ObservationRepository observations;
    private final DnsProbe probe;
    private final AlertService alerts;
    private final AtomicBoolean running = new AtomicBoolean();

    public DnsCheckJob(BrandRepository brands, CandidateRepository candidates, ObservationRepository observations,
                       DnsProbe probe, AlertService alerts) {
        this.brands = brands;
        this.candidates = candidates;
        this.observations = observations;
        this.probe = probe;
        this.alerts = alerts;
    }

    @Scheduled(cron = "${lookalike.dns.cron:0 0 6 * * *}")
    public void scheduled() {
        runOnce();
    }

    public Optional<Summary> runOnce() {
        if (!running.compareAndSet(false, true)) {
            log.info("DNS check already running; skipping this trigger");
            return Optional.empty();
        }
        try {
            return Optional.of(checkAll());
        } finally {
            running.set(false);
        }
    }

    private Summary checkAll() {
        Map<Long, Set<String>> owned = brands.findAll().stream()
                .collect(Collectors.toMap(Brand::id, Brand::ownedDomains));
        int checked = 0;
        int resolving = 0;
        int inconclusive = 0;
        int raised = 0;
        log.info("DNS check started");
        for (Candidate c : candidates.findAll()) {
            if (owned.getOrDefault(c.brandId(), Set.of()).contains(c.domain())) {
                continue; // allowlisted after it was generated or seen
            }
            try {
                Optional<Observation> previous = observations.latestConclusive(c.id());
                Observation current = probe.probe(c.id(), c.domain());
                checked++;
                if (current.isResolving()) {
                    resolving++;
                }
                if (!current.status().isConclusive()) {
                    inconclusive++;
                }
                boolean deliveryFailed = false;
                for (ChangeDetector.Detection d : ChangeDetector.detect(previous, current)) {
                    switch (alerts.raise(c, current, d.reason(), d.severity())) {
                        case SENT -> raised++;
                        case FAILED -> deliveryFailed = true;
                        case DUPLICATE -> { }
                    }
                }
                // Alerts are derived from the transition previous -> current. If any delivery failed,
                // leave `previous` as the latest observation so the next run sees the same transition
                // and retries; alerts that did go out are deduped by the alerts table.
                if (deliveryFailed) {
                    log.warn("Not recording observation for {} so the failed alert is retried next run", c.domain());
                } else {
                    observations.insert(current);
                }
            } catch (RuntimeException e) {
                log.warn("DNS check failed for {}: {}", c.domain(), e.toString());
            }
        }
        Summary summary = new Summary(checked, resolving, inconclusive, raised);
        log.info("DNS check finished: {} checked, {} resolving, {} inconclusive, {} new alerts",
                summary.checked(), summary.resolving(), summary.inconclusive(), summary.alerts());
        return summary;
    }
}
