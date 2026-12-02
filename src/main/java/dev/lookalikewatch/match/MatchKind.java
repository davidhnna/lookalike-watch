package dev.lookalikewatch.match;

public enum MatchKind {
    /** Same skeleton as the brand: visually identical. */
    HOMOGLYPH,
    /** Exact brand label under a different suffix. */
    TLD_SWAP,
    /** Brand label with hyphens inserted. */
    HYPHENATION,
    /** Within the Damerau-Levenshtein threshold. */
    EDIT_DISTANCE,
    /** Brand or keyword plus a phishing word (login, billing, ...). */
    COMBOSQUAT,
    /** Brand label used as a subdomain of someone else's domain. */
    BRAND_IN_SUBDOMAIN,
    /** Long, distinctive brand word contained in the label. */
    CONTAINS
}
