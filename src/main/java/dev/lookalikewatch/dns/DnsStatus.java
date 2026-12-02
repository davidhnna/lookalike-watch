package dev.lookalikewatch.dns;

/** Outcome of a lookup. Only conclusive outcomes are used to detect state changes. */
public enum DnsStatus {
    NOERROR,
    NXDOMAIN,
    SERVFAIL,
    TIMEOUT,
    ERROR,
    /** Observation came from a CT sighting; DNS was not queried. */
    NOT_CHECKED;

    /** NOERROR and NXDOMAIN say something about the domain; the rest only say the lookup failed. */
    public boolean isConclusive() {
        return this == NOERROR || this == NXDOMAIN;
    }
}
