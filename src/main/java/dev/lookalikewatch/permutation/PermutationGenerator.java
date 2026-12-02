package dev.lookalikewatch.permutation;

import java.net.IDN;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Generates typosquat / lookalike candidates for a registrable domain.
 *
 * <p>Pure function of (config, domain, allowlist): no network, no clock, no randomness. Output is
 * deduplicated by ASCII domain (first technique in {@link Technique} order wins) and sorted by
 * domain, so two runs always produce identical lists.
 */
public final class PermutationGenerator {

    private static final String VOWELS = "aeiou";

    private final GeneratorConfig config;

    public PermutationGenerator(GeneratorConfig config) {
        this.config = Objects.requireNonNull(config, "config");
    }

    public PermutationGenerator() {
        this(GeneratorConfig.defaults());
    }

    public List<Permutation> generate(String primaryDomain, Collection<String> allowlistedDomains) {
        DomainName origin = DomainName.parse(primaryDomain);
        Set<String> excluded = allowlistedDomains.stream()
                .map(DomainName::toAscii)
                .collect(Collectors.toSet());
        excluded.add(origin.asString());

        Sink sink = new Sink(excluded);
        for (Technique technique : Technique.values()) {
            if (config.techniques().contains(technique)) {
                apply(technique, origin, sink);
            }
        }
        List<Permutation> out = new ArrayList<>(sink.results.values());
        out.sort(Comparator.comparing(Permutation::domain));
        return List.copyOf(out);
    }

    private void apply(Technique technique, DomainName origin, Sink sink) {
        String label = origin.label();
        String suffix = origin.suffix();
        switch (technique) {
            case OMISSION -> {
                for (int i = 0; i < label.length(); i++) {
                    sink.ascii(technique, label.substring(0, i) + label.substring(i + 1), suffix,
                            "omitted '" + label.charAt(i) + "'");
                }
            }
            case REPETITION -> {
                for (int i = 0; i < label.length(); i++) {
                    char c = label.charAt(i);
                    sink.ascii(technique, label.substring(0, i + 1) + c + label.substring(i + 1), suffix,
                            "doubled '" + c + "'");
                }
            }
            case TRANSPOSITION -> {
                for (int i = 0; i < label.length() - 1; i++) {
                    char a = label.charAt(i);
                    char b = label.charAt(i + 1);
                    if (a != b) {
                        sink.ascii(technique, label.substring(0, i) + b + a + label.substring(i + 2), suffix,
                                "swapped '" + a + b + "'→'" + b + a + "'");
                    }
                }
            }
            case ADJACENT_KEY -> {
                for (int i = 0; i < label.length(); i++) {
                    char c = label.charAt(i);
                    for (char n : Keyboard.neighbours(c).toCharArray()) {
                        sink.ascii(technique, replaceAt(label, i, n), suffix, c + "→" + n + " (adjacent key)");
                    }
                }
            }
            case VOWEL_SWAP -> {
                for (int i = 0; i < label.length(); i++) {
                    char c = label.charAt(i);
                    if (VOWELS.indexOf(c) < 0) {
                        continue;
                    }
                    for (char v : VOWELS.toCharArray()) {
                        if (v != c) {
                            sink.ascii(technique, replaceAt(label, i, v), suffix, c + "→" + v + " (vowel)");
                        }
                    }
                }
            }
            case BITSQUAT -> {
                for (int i = 0; i < label.length(); i++) {
                    char c = label.charAt(i);
                    for (int bit = 0; bit < 8; bit++) {
                        char flipped = Character.toLowerCase((char) (c ^ (1 << bit)));
                        if (flipped != c && isLdh(flipped)) {
                            sink.ascii(technique, replaceAt(label, i, flipped), suffix,
                                    c + "→" + flipped + " (bit " + bit + " flip)");
                        }
                    }
                }
            }
            case HYPHENATION -> {
                for (int i = 1; i < label.length(); i++) {
                    sink.ascii(technique, label.substring(0, i) + "-" + label.substring(i), suffix,
                            "hyphen after '" + label.substring(0, i) + "'");
                }
            }
            case SUBDOMAIN -> {
                for (int i = 1; i < label.length(); i++) {
                    sink.ascii(technique, label.substring(0, i) + "." + label.substring(i), suffix,
                            "dot after '" + label.substring(0, i) + "'");
                }
            }
            case TLD_SWAP -> {
                for (String tld : config.swapTlds()) {
                    sink.ascii(technique, label, tld, "." + suffix + "→." + tld);
                }
            }
            case EMBEDDED_TLD -> {
                String flatSuffix = suffix.replace('.', '-');
                String joinedSuffix = suffix.replace(".", "");
                for (String tld : config.swapTlds()) {
                    sink.ascii(technique, label + "-" + flatSuffix, tld, "suffix embedded as '-" + flatSuffix + "'");
                    sink.ascii(technique, label + joinedSuffix, tld, "suffix embedded as '" + joinedSuffix + "'");
                }
            }
            case KEYWORD_ADDON -> {
                List<String> suffixes = new ArrayList<>();
                suffixes.add(suffix);
                config.swapTlds().stream().filter(t -> !t.equals(suffix)).forEach(suffixes::add);
                for (String keyword : config.keywords()) {
                    for (String s : suffixes) {
                        sink.ascii(technique, label + "-" + keyword, s, "keyword '" + keyword + "'");
                    }
                }
            }
            case HOMOGLYPH_ASCII -> {
                for (String[] pair : Homoglyphs.ASCII_PAIRS) {
                    replaceEach(label, pair[0], pair[1], suffix, sink);
                    replaceEach(label, pair[1], pair[0], suffix, sink);
                }
            }
            case HOMOGLYPH_UNICODE -> {
                for (int i = 0; i < label.length(); i++) {
                    char c = label.charAt(i);
                    String glyphs = Homoglyphs.UNICODE.get(c);
                    if (glyphs == null) {
                        continue;
                    }
                    for (char g : glyphs.toCharArray()) {
                        sink.unicode(replaceAt(label, i, g), suffix,
                                c + "→" + g + " (U+" + HexFormat.of().withUpperCase().toHexDigits(g) + ")");
                    }
                }
            }
        }
    }

    private static void replaceEach(String label, String from, String to, String suffix, Sink sink) {
        int idx = label.indexOf(from);
        while (idx >= 0) {
            String candidate = label.substring(0, idx) + to + label.substring(idx + from.length());
            sink.ascii(Technique.HOMOGLYPH_ASCII, candidate, suffix, from + "→" + to);
            idx = label.indexOf(from, idx + 1);
        }
    }

    private static String replaceAt(String s, int i, char c) {
        return s.substring(0, i) + c + s.substring(i + 1);
    }

    private static boolean isLdh(char c) {
        return (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9') || c == '-';
    }

    /** Validates, dedupes (first wins) and applies the exclusion list. */
    private static final class Sink {
        private final Set<String> excluded;
        private final Map<String, Permutation> results = new LinkedHashMap<>();

        Sink(Set<String> excluded) {
            this.excluded = excluded;
        }

        /** {@code labels} may contain a dot (subdomain insertion); every label must be valid LDH. */
        void ascii(Technique technique, String labels, String suffix, String detail) {
            for (String part : labels.split("\\.", -1)) {
                if (!DomainName.isValidLabel(part)) {
                    return;
                }
            }
            String domain = labels + "." + suffix;
            put(new Permutation(domain, domain, technique, detail));
        }

        void unicode(String unicodeLabel, String suffix, String detail) {
            String aLabel;
            try {
                aLabel = IDN.toASCII(unicodeLabel, IDN.USE_STD3_ASCII_RULES);
            } catch (IllegalArgumentException e) {
                return; // not representable under IDNA; skip rather than emit garbage
            }
            if (!aLabel.startsWith("xn--") || !DomainName.isValidLabel(aLabel)) {
                return; // e.g. IDNA mapped the glyph back to plain ASCII
            }
            put(new Permutation(aLabel + "." + suffix, unicodeLabel + "." + suffix,
                    Technique.HOMOGLYPH_UNICODE, detail));
        }

        private void put(Permutation p) {
            if (!excluded.contains(p.domain())) {
                results.putIfAbsent(p.domain(), p);
            }
        }
    }
}
