package dev.lookalikewatch.match;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;

/**
 * Reduces a label to a confusables "skeleton" in the spirit of Unicode TR39: two labels with the
 * same skeleton look the same to a reader. This is a deliberately small, readable subset of the
 * TR39 data covering what typosquatters actually use against Latin brand names.
 *
 * <p>Steps, in order: map Cyrillic/Greek/other lookalikes to Latin; strip diacritics; lowercase;
 * then collapse ASCII lookalikes ({@code rn→m}, {@code vv→w}, {@code cl→d}, {@code 0→o},
 * {@code 1/i→l}, {@code 5→s}).
 */
public final class Confusables {

    /** Skeleton plus the substitutions that produced it, for human-readable reasons. */
    public record Skeleton(String value, List<String> substitutions) {
        public Skeleton {
            substitutions = List.copyOf(substitutions);
        }
    }

    private static final Map<Integer, String> TO_LATIN = Map.ofEntries(
            // Cyrillic
            Map.entry(0x0430, "a"), Map.entry(0x0441, "c"), Map.entry(0x0501, "d"), Map.entry(0x0435, "e"),
            Map.entry(0x04BB, "h"), Map.entry(0x0456, "i"), Map.entry(0x0458, "j"), Map.entry(0x04CF, "l"),
            Map.entry(0x043E, "o"), Map.entry(0x0440, "p"), Map.entry(0x0455, "s"), Map.entry(0x0445, "x"),
            Map.entry(0x0443, "y"), Map.entry(0x051B, "q"), Map.entry(0x051D, "w"),
            // Greek
            Map.entry(0x03BF, "o"), Map.entry(0x03B1, "a"), Map.entry(0x03B5, "e"), Map.entry(0x03B9, "i"),
            Map.entry(0x03BA, "k"), Map.entry(0x03BD, "v"), Map.entry(0x03C1, "p"), Map.entry(0x03C5, "u"),
            Map.entry(0x03C7, "x"),
            // Armenian / Latin extensions
            Map.entry(0x0578, "n"), Map.entry(0x057D, "u"), Map.entry(0x0261, "g"), Map.entry(0x0131, "i"),
            Map.entry(0x0269, "i"), Map.entry(0x1D0F, "o"));

    /** Applied left to right after Unicode folding. Multi-char first. */
    private static final String[][] ASCII = {
            {"rn", "m"}, {"vv", "w"}, {"cl", "d"}, {"0", "o"}, {"1", "l"}, {"i", "l"}, {"5", "s"}};

    private Confusables() {
    }

    public static Skeleton skeleton(String unicodeLabel) {
        List<String> subs = new ArrayList<>();
        StringBuilder folded = new StringBuilder(unicodeLabel.length());
        unicodeLabel.codePoints().forEach(cp -> {
            String latin = TO_LATIN.get(cp);
            if (latin != null) {
                subs.add(new String(Character.toChars(cp)) + "→" + latin + " (U+" + hex(cp) + ")");
                folded.append(latin);
                return;
            }
            String ch = new String(Character.toChars(cp));
            String stripped = Normalizer.normalize(ch, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
            if (!stripped.equals(ch) && !stripped.isEmpty()) {
                subs.add(ch + "→" + stripped + " (U+" + hex(cp) + ")");
                folded.append(stripped);
            } else {
                folded.append(ch);
            }
        });

        String s = folded.toString().toLowerCase(java.util.Locale.ROOT);
        for (String[] pair : ASCII) {
            if (s.contains(pair[0])) {
                subs.add(pair[0] + "→" + pair[1]);
                s = s.replace(pair[0], pair[1]);
            }
        }
        return new Skeleton(s, subs);
    }

    private static String hex(int cp) {
        return HexFormat.of().withUpperCase().toHexDigits((short) cp);
    }
}
