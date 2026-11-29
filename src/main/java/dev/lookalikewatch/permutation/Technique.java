package dev.lookalikewatch.permutation;

/**
 * Permutation techniques, in the order the generator applies them.
 * When two techniques produce the same domain, the earlier one is recorded.
 */
public enum Technique {
    OMISSION,
    REPETITION,
    TRANSPOSITION,
    ADJACENT_KEY,
    VOWEL_SWAP,
    BITSQUAT,
    HYPHENATION,
    SUBDOMAIN,
    TLD_SWAP,
    EMBEDDED_TLD,
    KEYWORD_ADDON,
    HOMOGLYPH_ASCII,
    HOMOGLYPH_UNICODE
}
