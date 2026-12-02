package dev.lookalikewatch.match;

import java.net.IDN;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * Decides whether an arbitrary hostname (typically a SAN from a certificate) impersonates a brand.
 * Pure and thread-safe. Checks run from most to least specific; the first hit wins.
 */
public final class SimilarityMatcher {

    private final MatcherConfig config;

    public SimilarityMatcher(MatcherConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    public SimilarityMatcher() {
        this(MatcherConfig.defaults());
    }

    public Optional<Match> match(String hostname, BrandProfile brand) {
        String domain = normalize(hostname);
        if (domain == null || brand.owns(domain)) {
            return Optional.empty();
        }
        RegistrableSplit split = RegistrableSplit.of(domain);
        if (split == null) {
            return Optional.empty();
        }
        String label = split.label();
        String unicodeLabel = IDN.toUnicode(label);
        Confusables.Skeleton skeleton = Confusables.skeleton(unicodeLabel);
        String target = brand.primaryDomain();

        if (label.equals(brand.label())) {
            return hit(domain, MatchKind.TLD_SWAP, 0.95, "same name as " + target + " on ." + split.suffix());
        }
        if (skeleton.value().equals(brand.skeleton().value())) {
            return hit(domain, MatchKind.HOMOGLYPH, 0.98,
                    "visually identical to " + target + ": " + homoglyphs(skeleton, brand) + " homoglyph");
        }
        if (label.indexOf('-') >= 0 && label.replace("-", "").equals(brand.label())) {
            return hit(domain, MatchKind.HYPHENATION, 0.9, "hyphenated " + target + " ('" + label + "')");
        }

        Optional<Match> edit = editDistance(domain, label, unicodeLabel, skeleton, brand);
        if (edit.isPresent()) {
            return edit;
        }

        Optional<Match> combo = keywordMatch(domain, label, skeleton, brand);
        if (combo.isPresent()) {
            return combo;
        }

        for (String sub : split.subLabels()) {
            boolean exact = sub.equals(brand.label())
                    || Confusables.skeleton(IDN.toUnicode(sub)).value().equals(brand.skeleton().value());
            boolean embedded = brand.label().length() >= config.minLengthForContainment() && sub.contains(brand.label());
            if (exact || embedded) {
                return hit(domain, MatchKind.BRAND_IN_SUBDOMAIN, 0.85,
                        "uses '" + brand.label() + "' as a subdomain of " + split.registrableDomain());
            }
        }
        return Optional.empty();
    }

    private Optional<Match> editDistance(String domain, String label, String unicodeLabel,
                                         Confusables.Skeleton skeleton, BrandProfile brand) {
        if (brand.label().length() < config.minLabelLengthForEdits()) {
            return Optional.empty();
        }
        int raw = EditDistance.damerauLevenshtein(unicodeLabel, brand.label());
        int skel = EditDistance.damerauLevenshtein(skeleton.value(), brand.skeleton().value());
        int d = Math.min(raw, skel);
        if (d < 1 || d > config.maxEdits()) {
            return Optional.empty();
        }
        double score = 1.0 - (double) d / Math.max(brand.label().length(), label.length());
        String reason = d + " edit" + (d == 1 ? "" : "s") + " from " + brand.primaryDomain();
        if (d == 1 && raw == 1) {
            reason += ": " + EditDistance.describeSingleEdit(unicodeLabel, brand.label());
        } else if (d == 1) {
            reason += ": " + EditDistance.describeSingleEdit(skeleton.value(), brand.skeleton().value())
                    + " plus " + homoglyphs(skeleton, brand) + " homoglyph";
        }
        return hit(domain, MatchKind.EDIT_DISTANCE, score, reason);
    }

    private Optional<Match> keywordMatch(String domain, String label, Confusables.Skeleton skeleton, BrandProfile brand) {
        for (String keyword : brand.keywords()) {
            String keywordSkeleton = Confusables.skeleton(keyword).value();
            boolean present = label.contains(keyword) || skeleton.value().contains(keywordSkeleton);
            if (!present) {
                continue;
            }
            String rest = label.contains(keyword) ? label.replace(keyword, " ") : label;
            String word = suspiciousWord(rest);
            if (word != null) {
                return hit(domain, MatchKind.COMBOSQUAT, 0.85, "'" + keyword + "' + '" + word + "'");
            }
            if (keyword.length() >= config.minLengthForContainment()) {
                return hit(domain, MatchKind.CONTAINS, 0.65, "contains brand word '" + keyword + "'");
            }
        }
        return Optional.empty();
    }

    private String suspiciousWord(String text) {
        for (String word : config.suspiciousWords()) {
            if (text.contains(word)) {
                return word;
            }
        }
        return null;
    }

    private static String homoglyphs(Confusables.Skeleton candidate, BrandProfile brand) {
        List<String> subs = candidate.substitutions();
        if (subs.isEmpty()) {
            // The brand itself contains the confusable sequence (e.g. brand "corner", candidate "comer").
            subs = brand.skeleton().substitutions().stream().map(SimilarityMatcher::reverse).toList();
        }
        return String.join(", ", subs);
    }

    private static String reverse(String sub) {
        int arrow = sub.indexOf('→');
        return arrow < 0 ? sub : sub.substring(arrow + 1) + "→" + sub.substring(0, arrow);
    }

    private static Optional<Match> hit(String domain, MatchKind kind, double score, String reason) {
        return Optional.of(new Match(domain, kind, Math.round(score * 100) / 100.0, reason));
    }

    /** Lowercase ASCII form without wildcard prefix or trailing dot; null when not a valid hostname. */
    static String normalize(String hostname) {
        if (hostname == null) {
            return null;
        }
        String h = hostname.strip().toLowerCase(Locale.ROOT);
        if (h.startsWith("*.")) {
            h = h.substring(2);
        }
        if (h.endsWith(".")) {
            h = h.substring(0, h.length() - 1);
        }
        if (h.isEmpty()) {
            return null;
        }
        try {
            return IDN.toASCII(h).toLowerCase(Locale.ROOT);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
