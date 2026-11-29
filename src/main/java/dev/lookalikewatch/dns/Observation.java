package dev.lookalikewatch.dns;

import dev.lookalikewatch.alert.Severity;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Point-in-time state of a candidate domain.
 *
 * @param certIssuer    set when a CT sighting produced this observation, otherwise null
 * @param certNotBefore set when a CT sighting produced this observation, otherwise null
 */
public record Observation(
        long candidateId,
        Instant observedAt,
        DnsStatus status,
        boolean hasA,
        boolean hasMx,
        boolean hasNs,
        List<String> resolvedIps,
        boolean certSeen,
        String certIssuer,
        Instant certNotBefore) {

    public Observation {
        Objects.requireNonNull(observedAt, "observedAt");
        Objects.requireNonNull(status, "status");
        resolvedIps = List.copyOf(resolvedIps);
    }

    public static Observation dns(long candidateId, Instant at, DnsStatus status,
                                  boolean hasA, boolean hasMx, boolean hasNs, List<String> ips) {
        return new Observation(candidateId, at, status, hasA, hasMx, hasNs, ips, false, null, null);
    }

    /** The domain exists and has at least one of A / MX / NS. */
    public boolean isResolving() {
        return status == DnsStatus.NOERROR && (hasA || hasMx || hasNs);
    }

    public Optional<Severity> severity() {
        if (!isResolving()) {
            return Optional.empty();
        }
        if (hasMx) {
            return Optional.of(Severity.HIGH);
        }
        return Optional.of(hasA ? Severity.MEDIUM : Severity.LOW);
    }
}
