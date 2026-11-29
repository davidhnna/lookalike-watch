package dev.lookalikewatch.persistence;

import static org.assertj.core.api.Assertions.assertThat;

import dev.lookalikewatch.alert.AlertReason;
import dev.lookalikewatch.alert.AlertRepository;
import dev.lookalikewatch.alert.Severity;
import dev.lookalikewatch.brand.BrandRepository;
import dev.lookalikewatch.candidate.Candidate;
import dev.lookalikewatch.candidate.CandidateRepository;
import dev.lookalikewatch.candidate.CandidateSource;
import dev.lookalikewatch.dns.DnsStatus;
import dev.lookalikewatch.dns.Observation;
import dev.lookalikewatch.dns.ObservationRepository;
import dev.lookalikewatch.permutation.Permutation;
import dev.lookalikewatch.permutation.Technique;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;

@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({BrandRepository.class, CandidateRepository.class, ObservationRepository.class, AlertRepository.class})
class RepositoryIntegrationTest extends PostgresTestBase {

    private static final Instant T0 = Instant.parse("2026-11-01T00:00:00Z");

    @Autowired BrandRepository brands;
    @Autowired CandidateRepository candidates;
    @Autowired ObservationRepository observations;
    @Autowired AlertRepository alerts;
    @Autowired JdbcTemplate jdbc;

    /** The container is shared with other test classes; start each test from empty tables (rolled back after). */
    @BeforeEach
    void cleanTables() {
        jdbc.execute("TRUNCATE monitored_brands RESTART IDENTITY CASCADE");
    }

    private long brand() {
        return brands.upsert("Acme Dental", "acmedental.ca", List.of("acmedental"), List.of("acmedental.com"));
    }

    private static Permutation perm(String domain) {
        return new Permutation(domain, domain, Technique.TLD_SWAP, ".ca→.net");
    }

    @Test
    void brandUpsertIsIdempotentAndUpdatesFields() {
        long first = brand();
        long second = brands.upsert("Acme Dental Clinic", "acmedental.ca", List.of("acme"), List.of());

        assertThat(second).isEqualTo(first);
        assertThat(brands.findAll()).singleElement().satisfies(b -> {
            assertThat(b.name()).isEqualTo("Acme Dental Clinic");
            assertThat(b.keywords()).containsExactly("acme");
            assertThat(b.allowlistedDomains()).isEmpty();
        });
    }

    @Test
    void candidateInsertDedupesPerBrand() {
        long brandId = brand();

        int added = candidates.insertPermutations(brandId, List.of(perm("acmedental.net"), perm("acmedental.org")));
        int again = candidates.insertPermutations(brandId, List.of(perm("acmedental.net"), perm("acmedental.shop")));

        assertThat(added).isEqualTo(2);
        assertThat(again).isEqualTo(1);
        assertThat(candidates.findAll()).extracting(Candidate::domain)
                .containsExactlyInAnyOrder("acmedental.net", "acmedental.org", "acmedental.shop");
        assertThat(candidates.findAll()).allSatisfy(c -> {
            assertThat(c.source()).isEqualTo(CandidateSource.PERMUTATION);
            assertThat(c.brandName()).isEqualTo("Acme Dental");
            assertThat(c.generationMethod()).isEqualTo("TLD_SWAP");
        });
    }

    @Test
    void latestConclusiveSkipsTransientFailures() {
        long id = seedCandidate();
        observations.insert(Observation.dns(id, T0, DnsStatus.NOERROR, true, false, true, List.of("192.0.2.1")));
        observations.insert(Observation.dns(id, T0.plusSeconds(60), DnsStatus.TIMEOUT, false, false, false, List.of()));

        Observation latest = observations.latestConclusive(id).orElseThrow();

        assertThat(latest.status()).isEqualTo(DnsStatus.NOERROR);
        assertThat(latest.observedAt()).isEqualTo(T0);
        assertThat(latest.resolvedIps()).containsExactly("192.0.2.1");
    }

    @Test
    void latestConclusiveIsEmptyWithoutHistory() {
        assertThat(observations.latestConclusive(seedCandidate())).isEmpty();
    }

    @Test
    void alertIsRecordedOncePerReasonAndChannel() {
        long id = seedCandidate();

        assertThat(alerts.tryRecord(id, Severity.HIGH, AlertReason.NEWLY_RESOLVING, "dry-run", "m")).isPresent();
        assertThat(alerts.tryRecord(id, Severity.HIGH, AlertReason.NEWLY_RESOLVING, "dry-run", "m")).isEmpty();
        assertThat(alerts.tryRecord(id, Severity.HIGH, AlertReason.GAINED_MX, "dry-run", "m")).isPresent();
        assertThat(alerts.tryRecord(id, Severity.HIGH, AlertReason.NEWLY_RESOLVING, "discord", "m")).isPresent();
        assertThat(alerts.countFor(id)).isEqualTo(3);
    }

    @Test
    void deletedAlertSlotCanBeClaimedAgain() {
        long id = seedCandidate();
        long alertId = alerts.tryRecord(id, Severity.LOW, AlertReason.NEWLY_RESOLVING, "discord", "m").orElseThrow();

        alerts.delete(alertId);

        assertThat(alerts.tryRecord(id, Severity.LOW, AlertReason.NEWLY_RESOLVING, "discord", "m")).isPresent();
    }

    private long seedCandidate() {
        long brandId = brand();
        candidates.insertPermutations(brandId, List.of(perm("acmedental.net")));
        return candidates.findAll().get(0).id();
    }
}
