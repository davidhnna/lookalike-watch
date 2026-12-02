package dev.lookalikewatch.ct;

import dev.lookalikewatch.alert.AlertReason;
import dev.lookalikewatch.alert.AlertService;
import dev.lookalikewatch.alert.Severity;
import dev.lookalikewatch.brand.BrandRepository;
import dev.lookalikewatch.candidate.Candidate;
import dev.lookalikewatch.candidate.CandidateRepository;
import dev.lookalikewatch.dns.DnsStatus;
import dev.lookalikewatch.dns.Observation;
import dev.lookalikewatch.dns.ObservationRepository;
import dev.lookalikewatch.match.BrandProfile;
import dev.lookalikewatch.match.Match;
import dev.lookalikewatch.match.MatchKind;
import dev.lookalikewatch.match.SimilarityMatcher;
import java.net.IDN;
import java.time.Clock;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Runs every name in a CT entry through the matcher for every brand and stores hits as
 * {@code CT_LOG} candidates with a certificate observation, raising a CT alert once per candidate.
 * The daily DNS check then picks those candidates up like any other.
 */
@Component
public class CtMatchRecorder {

    private static final Logger log = LoggerFactory.getLogger(CtMatchRecorder.class);

    private final BrandRepository brands;
    private final CandidateRepository candidates;
    private final ObservationRepository observations;
    private final AlertService alerts;
    private final SimilarityMatcher matcher;
    private final Clock clock;

    public CtMatchRecorder(BrandRepository brands, CandidateRepository candidates, ObservationRepository observations,
                           AlertService alerts, SimilarityMatcher matcher, Clock clock) {
        this.brands = brands;
        this.candidates = candidates;
        this.observations = observations;
        this.alerts = alerts;
        this.matcher = matcher;
        this.clock = clock;
    }

    /** Snapshot brands once per poll; the handler is then cheap per entry. */
    public Consumer<CtEntry> handlerForCurrentBrands() {
        List<BrandProfile> profiles = brands.findAll().stream()
                .map(b -> BrandProfile.of(b.id(), b.primaryDomain(), b.keywords(), b.allowlistedDomains()))
                .toList();
        return entry -> record(entry, profiles);
    }

    void record(CtEntry entry, List<BrandProfile> profiles) {
        Set<String> seen = new HashSet<>();
        for (String name : entry.dnsNames()) {
            for (BrandProfile brand : profiles) {
                Optional<Match> match = matcher.match(name, brand);
                if (match.isEmpty() || !seen.add(brand.brandId() + "/" + match.get().domain())) {
                    continue;
                }
                store(entry, brand, match.get());
            }
        }
    }

    private void store(CtEntry entry, BrandProfile brand, Match match) {
        Candidate candidate = candidates.upsertCtSighting(brand.brandId(), match.domain(),
                IDN.toUnicode(match.domain()), match.kind().name(), match.reason());
        Observation observation = new Observation(candidate.id(), clock.instant(), DnsStatus.NOT_CHECKED,
                false, false, false, List.of(), true, entry.issuer(), entry.notBefore());
        observations.insert(observation);
        AlertService.Outcome outcome = alerts.raise(candidate, observation, AlertReason.CT_CERTIFICATE, severity(match));
        log.info("CT match: {} for {} ({}) in {} #{} [alert {}]", match.domain(), brand.primaryDomain(), match.reason(),
                entry.source(), entry.index(), outcome);
    }

    /** A certificate means the lookalike is live with HTTPS; a visually identical one is the worst case. */
    static Severity severity(Match match) {
        return match.kind() == MatchKind.HOMOGLYPH ? Severity.HIGH : Severity.MEDIUM;
    }
}
