package dev.lookalikewatch.dns;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

/** Rate-limited A/MX/NS probe that turns three answers into one {@link Observation}. */
public final class DnsProbe {

    private final DnsResolver resolver;
    private final RateLimiter rateLimiter;
    private final Clock clock;

    public DnsProbe(DnsResolver resolver, RateLimiter rateLimiter, Clock clock) {
        this.resolver = Objects.requireNonNull(resolver, "resolver");
        this.rateLimiter = Objects.requireNonNull(rateLimiter, "rateLimiter");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Observation probe(long candidateId, String domain) {
        DnsAnswer a = query(domain, RecordType.A);
        if (a.status() == DnsStatus.NXDOMAIN) {
            // The name does not exist; MX and NS would say the same. Save the queries.
            return Observation.dns(candidateId, clock.instant(), DnsStatus.NXDOMAIN, false, false, false, List.of());
        }
        DnsAnswer mx = query(domain, RecordType.MX);
        DnsAnswer ns = query(domain, RecordType.NS);

        return Observation.dns(candidateId, clock.instant(), combine(a, mx, ns),
                a.hasRecords(), mx.hasRecords(), ns.hasRecords(), a.hasRecords() ? a.values() : List.of());
    }

    private DnsAnswer query(String domain, RecordType type) {
        rateLimiter.acquire();
        return resolver.query(domain, type);
    }

    /** First inconclusive status wins, so a partial failure is never read as "has no MX". */
    private static DnsStatus combine(DnsAnswer... answers) {
        boolean nx = false;
        for (DnsAnswer answer : answers) {
            if (!answer.status().isConclusive()) {
                return answer.status();
            }
            nx |= answer.status() == DnsStatus.NXDOMAIN;
        }
        return nx ? DnsStatus.NXDOMAIN : DnsStatus.NOERROR;
    }
}
