package dev.lookalikewatch.permutation;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Tunables for {@link PermutationGenerator}.
 *
 * @param swapTlds   suffixes used for TLD swaps, embedded-TLD and keyword combos
 * @param keywords   combosquat words appended as {@code label-keyword}
 * @param techniques which techniques to run
 */
public record GeneratorConfig(List<String> swapTlds, List<String> keywords, Set<Technique> techniques) {

    public static final List<String> DEFAULT_TLDS =
            List.of("ca", "com", "net", "co", "org", "info", "shop", "online");

    public static final List<String> DEFAULT_KEYWORDS =
            List.of("login", "secure", "portal", "support", "billing");

    public GeneratorConfig {
        swapTlds = List.copyOf(swapTlds);
        keywords = List.copyOf(keywords);
        techniques = techniques.isEmpty() ? EnumSet.noneOf(Technique.class) : EnumSet.copyOf(techniques);
    }

    public static GeneratorConfig defaults() {
        return new GeneratorConfig(DEFAULT_TLDS, DEFAULT_KEYWORDS, EnumSet.allOf(Technique.class));
    }

    public GeneratorConfig withOnly(Technique first, Technique... rest) {
        return new GeneratorConfig(swapTlds, keywords, EnumSet.of(first, rest));
    }
}
