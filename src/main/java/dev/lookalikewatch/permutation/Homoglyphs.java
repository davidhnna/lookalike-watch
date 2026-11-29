package dev.lookalikewatch.permutation;

import java.util.List;
import java.util.Map;

/**
 * Lookalike tables used by the generator.
 *
 * <p>ASCII pairs are applied in both directions. Note that DNS is case-insensitive, so an
 * uppercase {@code I} standing in for {@code l} is the same registration as lowercase {@code i};
 * the table therefore lists {@code l↔i} rather than {@code l↔I}.
 *
 * <p>The Unicode set is deliberately small: Cyrillic/Greek letters that render identically to
 * Latin in common fonts, plus a few Latin-with-diacritic forms that ccTLD registries such as
 * CIRA (.ca) actually accept.
 */
final class Homoglyphs {

    /** Multi-char and single-char ASCII lookalikes. Each pair is used both ways. */
    static final List<String[]> ASCII_PAIRS = List.of(
            new String[] {"m", "rn"},
            new String[] {"w", "vv"},
            new String[] {"d", "cl"},
            new String[] {"l", "1"},
            new String[] {"l", "i"},
            new String[] {"i", "1"},
            new String[] {"o", "0"},
            new String[] {"s", "5"},
            new String[] {"g", "q"},
            new String[] {"u", "v"});

    static final Map<Character, String> UNICODE = Map.ofEntries(
            Map.entry('a', "аàáâ"),   // Cyrillic а, à á â
            Map.entry('c', "сç"),               // Cyrillic с, ç
            Map.entry('d', "ԁ"),                     // Cyrillic ԁ
            Map.entry('e', "еéèê"),   // Cyrillic е, é è ê
            Map.entry('h', "һ"),                     // Cyrillic һ
            Map.entry('i', "іíîï"),   // Cyrillic і, í î ï
            Map.entry('j', "ј"),                     // Cyrillic ј
            Map.entry('l', "ӏ"),                     // Cyrillic ӏ
            Map.entry('n', "ոñ"),               // Armenian ո, ñ
            Map.entry('o', "оοóô"),   // Cyrillic о, Greek ο, ó ô
            Map.entry('p', "р"),                     // Cyrillic р
            Map.entry('s', "ѕ"),                     // Cyrillic ѕ
            Map.entry('u', "úûü"),         // ú û ü
            Map.entry('x', "х"),                     // Cyrillic х
            Map.entry('y', "у"));                    // Cyrillic у

    private Homoglyphs() {
    }
}
