package dev.lookalikewatch.ct;

import java.time.Instant;
import java.util.List;

/**
 * One certificate (or precertificate) from a CT log, reduced to what matching needs.
 *
 * @param dnsNames  every dNSName SAN, as written in the certificate (may include wildcards)
 * @param issuer    readable issuer, e.g. {@code "Let's Encrypt (R12)"}
 * @param notBefore certificate validity start
 */
public record CtEntry(String source, long index, boolean precertificate, List<String> dnsNames,
                      String issuer, Instant notBefore) {

    public CtEntry {
        dnsNames = List.copyOf(dnsNames);
    }
}
