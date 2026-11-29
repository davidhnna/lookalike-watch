package dev.lookalikewatch.alert;

/** Stable alert codes; part of the dedupe key, so never rename a constant. */
public enum AlertReason {
    NEWLY_RESOLVING("first time this lookalike resolves in DNS"),
    GAINED_MX("lookalike gained mail (MX) records"),
    GAINED_A("lookalike gained an address (A) record"),
    CT_CERTIFICATE("TLS certificate issued for lookalike (Certificate Transparency)");

    private final String description;

    AlertReason(String description) {
        this.description = description;
    }

    public String description() {
        return description;
    }
}
