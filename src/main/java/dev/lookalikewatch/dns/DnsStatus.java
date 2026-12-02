package dev.lookalikewatch.dns;

/** Outcome of a lookup. Only conclusive outcomes are used to detect state changes. */
public enum DnsStatus {
    NOERROR,
    NXDOMAIN,
    SERVFAIL,
    TIMEOUT,
    ERROR;

    /** NOERROR and NXDOMAIN say something about the domain; the rest only say the lookup failed. */
    public boolean isConclusive() {
        return this == NOERROR || this == NXDOMAIN;
    }
}
