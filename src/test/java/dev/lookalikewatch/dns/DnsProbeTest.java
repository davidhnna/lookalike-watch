package dev.lookalikewatch.dns;

import static org.assertj.core.api.Assertions.assertThat;

import dev.lookalikewatch.alert.Severity;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class DnsProbeTest {

    private static final Instant NOW = Instant.parse("2026-11-28T12:00:00Z");

    private final FakeDnsResolver resolver = new FakeDnsResolver();
    private final DnsProbe probe = new DnsProbe(resolver,
            new RateLimiter(1_000_000, () -> 0L, nanos -> { }), Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void mailCapableLookalikeIsHighSeverity() {
        resolver.answer("acme-billing.com", RecordType.A, DnsAnswer.of("203.0.113.7"))
                .answer("acme-billing.com", RecordType.MX, DnsAnswer.of("mx.evil.example"))
                .answer("acme-billing.com", RecordType.NS, DnsAnswer.of("ns1.evil.example"));

        Observation o = probe.probe(42, "acme-billing.com");

        assertThat(o.candidateId()).isEqualTo(42);
        assertThat(o.observedAt()).isEqualTo(NOW);
        assertThat(o.status()).isEqualTo(DnsStatus.NOERROR);
        assertThat(o.hasA()).isTrue();
        assertThat(o.hasMx()).isTrue();
        assertThat(o.hasNs()).isTrue();
        assertThat(o.resolvedIps()).containsExactly("203.0.113.7");
        assertThat(o.severity()).contains(Severity.HIGH);
    }

    @Test
    void parkedDomainWithOnlyNsIsLow() {
        resolver.answer("acme.shop", RecordType.NS, DnsAnswer.of("ns1.parking.example"));

        Observation o = probe.probe(1, "acme.shop");

        assertThat(o.isResolving()).isTrue();
        assertThat(o.severity()).contains(Severity.LOW);
    }

    @Test
    void nxdomainSkipsMxAndNsQueries() {
        Observation o = probe.probe(1, "nothing-here.ca");

        assertThat(o.status()).isEqualTo(DnsStatus.NXDOMAIN);
        assertThat(o.isResolving()).isFalse();
        assertThat(resolver.queries).containsExactly("nothing-here.ca/A");
    }

    @Test
    void partialFailureIsInconclusiveNotMissingMx() {
        resolver.answer("acme.net", RecordType.A, DnsAnswer.of("198.51.100.1"))
                .answer("acme.net", RecordType.MX, DnsAnswer.failure(DnsStatus.TIMEOUT))
                .answer("acme.net", RecordType.NS, DnsAnswer.of("ns.example"));

        Observation o = probe.probe(1, "acme.net");

        assertThat(o.status()).isEqualTo(DnsStatus.TIMEOUT);
        assertThat(o.status().isConclusive()).isFalse();
        assertThat(o.isResolving()).isFalse();
    }

    @Test
    void servfailOnFirstQueryStillQueriesTheRest() {
        resolver.answer("acme.org", RecordType.A, DnsAnswer.failure(DnsStatus.SERVFAIL));

        Observation o = probe.probe(1, "acme.org");

        assertThat(o.status()).isEqualTo(DnsStatus.SERVFAIL);
        assertThat(resolver.queries).containsExactly("acme.org/A", "acme.org/MX", "acme.org/NS");
    }

    @Test
    void everyQueryGoesThroughTheRateLimiter() {
        int[] permits = {0};
        // acquire() reads the clock exactly once, so clock reads == permits taken.
        RateLimiter counting = new RateLimiter(1_000_000, () -> {
            permits[0]++;
            return 0L;
        }, n -> { });
        DnsProbe counted = new DnsProbe(resolver, counting, Clock.fixed(NOW, ZoneOffset.UTC));
        resolver.answer("acme.info", RecordType.A, DnsAnswer.of("192.0.2.1"));

        counted.probe(1, "acme.info");

        assertThat(permits[0]).isEqualTo(3).isEqualTo(resolver.queries.size());
    }
}
