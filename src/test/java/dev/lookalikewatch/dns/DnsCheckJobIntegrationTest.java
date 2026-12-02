package dev.lookalikewatch.dns;

import static org.assertj.core.api.Assertions.assertThat;

import dev.lookalikewatch.alert.Alert;
import dev.lookalikewatch.alert.AlertReason;
import dev.lookalikewatch.alert.AlertRepository;
import dev.lookalikewatch.alert.AlertSender;
import dev.lookalikewatch.alert.AlertService;
import dev.lookalikewatch.brand.BrandRepository;
import dev.lookalikewatch.candidate.CandidateRepository;
import dev.lookalikewatch.permutation.Permutation;
import dev.lookalikewatch.permutation.Technique;
import dev.lookalikewatch.persistence.PostgresTestBase;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

/** Full DNS check against Postgres with a fake resolver and a sender that can be made to fail. */
@JdbcTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({BrandRepository.class, CandidateRepository.class, ObservationRepository.class, AlertRepository.class})
class DnsCheckJobIntegrationTest extends PostgresTestBase {

    /** Fails while {@code failuresLeft > 0}; records what it delivered. */
    static final class FlakySender implements AlertSender {
        int failuresLeft;
        final List<Alert> delivered = new ArrayList<>();

        @Override
        public String channel() {
            return "test";
        }

        @Override
        public void send(Alert alert) {
            if (failuresLeft > 0) {
                failuresLeft--;
                throw new IllegalStateException("webhook down");
            }
            delivered.add(alert);
        }
    }

    @Autowired BrandRepository brands;
    @Autowired CandidateRepository candidates;
    @Autowired ObservationRepository observations;
    @Autowired AlertRepository alertRepository;
    @Autowired JdbcTemplate jdbc;

    private final FakeDnsResolver resolver = new FakeDnsResolver();
    private final FlakySender sender = new FlakySender();
    private DnsCheckJob job;
    private long candidateId;

    @BeforeEach
    void setUp() {
        jdbc.execute("TRUNCATE monitored_brands RESTART IDENTITY CASCADE");
        long brandId = brands.upsert("Acme Dental", "acmedental.ca", List.of(), List.of());
        candidates.insertPermutations(brandId,
                List.of(new Permutation("acmedental.net", "acmedental.net", Technique.TLD_SWAP, ".ca→.net")));
        candidateId = candidates.findAll().get(0).id();

        DnsProbe probe = new DnsProbe(resolver, new RateLimiter(1_000_000, () -> 0L, n -> { }),
                Clock.fixed(Instant.parse("2026-11-29T06:00:00Z"), ZoneOffset.UTC));
        job = new DnsCheckJob(brands, candidates, observations, probe, new AlertService(alertRepository, sender));
    }

    private void lookalikeHasWebAndMail() {
        resolver.answer("acmedental.net", RecordType.A, DnsAnswer.of("203.0.113.7"))
                .answer("acmedental.net", RecordType.MX, DnsAnswer.of("mx.evil.example"))
                .answer("acmedental.net", RecordType.NS, DnsAnswer.of("ns1.evil.example"));
    }

    @Test
    void alertsOnceWhenLookalikeStartsResolving() {
        lookalikeHasWebAndMail();

        DnsCheckJob.Summary first = job.runOnce().orElseThrow();
        DnsCheckJob.Summary second = job.runOnce().orElseThrow();

        assertThat(first.alerts()).isEqualTo(1);
        assertThat(second.alerts()).isZero();
        assertThat(sender.delivered).singleElement().satisfies(a -> {
            assertThat(a.reason()).isEqualTo(AlertReason.NEWLY_RESOLVING);
            assertThat(a.hasMx()).isTrue();
        });
    }

    @Test
    void failedDeliveryIsRetriedOnTheNextRun() {
        lookalikeHasWebAndMail();
        sender.failuresLeft = 1;

        DnsCheckJob.Summary failed = job.runOnce().orElseThrow();

        assertThat(failed.alerts()).isZero();
        assertThat(alertRepository.countFor(candidateId)).isZero();
        assertThat(observations.latestConclusive(candidateId)).as("observation held back").isEmpty();

        DnsCheckJob.Summary retried = job.runOnce().orElseThrow();

        assertThat(retried.alerts()).isEqualTo(1);
        assertThat(sender.delivered).extracting(Alert::reason).containsExactly(AlertReason.NEWLY_RESOLVING);
        assertThat(observations.latestConclusive(candidateId)).isPresent();
        assertThat(job.runOnce().orElseThrow().alerts()).isZero();
    }

    @Test
    void failedGainedMxIsRetriedWithoutRepeatingEarlierAlerts() {
        resolver.answer("acmedental.net", RecordType.NS, DnsAnswer.of("ns1.parking.example"));
        job.runOnce();                                    // NEWLY_RESOLVING (LOW) delivered
        lookalikeHasWebAndMail();
        sender.failuresLeft = 1;                          // first of GAINED_MX / GAINED_A fails

        job.runOnce();
        job.runOnce();

        assertThat(sender.delivered).extracting(Alert::reason)
                .containsExactlyInAnyOrder(AlertReason.NEWLY_RESOLVING, AlertReason.GAINED_MX, AlertReason.GAINED_A);
    }

    @Test
    void nxdomainIsRecordedWithoutAlerting() {
        DnsCheckJob.Summary summary = job.runOnce().orElseThrow();

        assertThat(summary.checked()).isEqualTo(1);
        assertThat(summary.alerts()).isZero();
        assertThat(observations.latestConclusive(candidateId)).hasValueSatisfying(
                o -> assertThat(o.status()).isEqualTo(DnsStatus.NXDOMAIN));
    }
}
