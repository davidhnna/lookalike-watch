package dev.lookalikewatch.alert;

public enum Severity {
    /** Registered but only delegated (NS) or parked. */
    LOW,
    /** Resolves to an address: a site can be hosted there. */
    MEDIUM,
    /** Has MX: it can send and receive mail, the core of invoice/phishing fraud. */
    HIGH
}
