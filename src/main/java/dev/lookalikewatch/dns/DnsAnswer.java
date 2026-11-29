package dev.lookalikewatch.dns;

import java.util.List;
import java.util.Objects;

/**
 * Result of one query.
 *
 * @param values record data of the requested type only (IPs for A, exchange/host names for MX/NS)
 */
public record DnsAnswer(DnsStatus status, List<String> values) {

    public DnsAnswer {
        Objects.requireNonNull(status, "status");
        values = List.copyOf(values);
    }

    public static DnsAnswer of(String... values) {
        return new DnsAnswer(DnsStatus.NOERROR, List.of(values));
    }

    public static DnsAnswer failure(DnsStatus status) {
        return new DnsAnswer(status, List.of());
    }

    public boolean hasRecords() {
        return status == DnsStatus.NOERROR && !values.isEmpty();
    }
}
