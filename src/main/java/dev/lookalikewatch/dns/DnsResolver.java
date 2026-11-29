package dev.lookalikewatch.dns;

/** Single-question DNS lookup. Implementations never throw for DNS-level failures. */
public interface DnsResolver {

    DnsAnswer query(String domain, RecordType type);
}
