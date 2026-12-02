package dev.lookalikewatch.match;

import java.util.List;

/**
 * @param maxEdits                     Damerau-Levenshtein threshold on the registrable label
 * @param minLabelLengthForEdits       brands with shorter labels only match exact/homoglyph forms;
 *                                     one edit on a 4-letter name hits too many real words
 * @param minLengthForContainment      a brand word must be at least this long to match by plain
 *                                     substring; shorter words need a phishing word alongside
 * @param suspiciousWords              combosquat words
 */
public record MatcherConfig(int maxEdits, int minLabelLengthForEdits, int minLengthForContainment,
                            List<String> suspiciousWords) {

    public static final List<String> DEFAULT_SUSPICIOUS_WORDS = List.of(
            "login", "signin", "logon", "secure", "verify", "verification", "account", "portal", "support",
            "billing", "invoice", "payment", "pay", "auth", "sso", "update", "webmail", "mail", "helpdesk",
            "service", "online", "wallet", "bank", "refund", "reset");

    public MatcherConfig {
        suspiciousWords = List.copyOf(suspiciousWords);
    }

    public static MatcherConfig defaults() {
        return new MatcherConfig(1, 5, 6, DEFAULT_SUSPICIOUS_WORDS);
    }
}
