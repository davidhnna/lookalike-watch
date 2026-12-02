package dev.lookalikewatch.permutation;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class PermutationGeneratorTest {

    private static final String BRAND = "acmedental.ca";

    private final PermutationGenerator generator = new PermutationGenerator();

    private Map<String, Permutation> generateIndexed(String domain, List<String> allowlist) {
        return generator.generate(domain, allowlist).stream()
                .collect(Collectors.toMap(Permutation::domain, Function.identity()));
    }

    static Stream<Arguments> expectedCandidates() {
        return Stream.of(
                Arguments.of("acmedenal.ca", Technique.OMISSION),
                Arguments.of("accmedental.ca", Technique.REPETITION),
                Arguments.of("acmedetnal.ca", Technique.TRANSPOSITION),
                Arguments.of("acmedwntal.ca", Technique.ADJACENT_KEY),
                Arguments.of("acmadental.ca", Technique.VOWEL_SWAP),
                Arguments.of("acmedmntal.ca", Technique.BITSQUAT),       // e(0x65) ^ 0x08 = m(0x6d)
                Arguments.of("acme-dental.ca", Technique.HYPHENATION),
                Arguments.of("acme.dental.ca", Technique.SUBDOMAIN),
                Arguments.of("acmedental.shop", Technique.TLD_SWAP),
                Arguments.of("acmedental-ca.com", Technique.EMBEDDED_TLD),
                Arguments.of("acmedentalca.net", Technique.EMBEDDED_TLD),
                Arguments.of("acmedental-login.ca", Technique.KEYWORD_ADDON),
                Arguments.of("acmedental-billing.com", Technique.KEYWORD_ADDON),
                Arguments.of("acrnedental.ca", Technique.HOMOGLYPH_ASCII),   // m → rn
                Arguments.of("acmedentai.ca", Technique.HOMOGLYPH_ASCII),    // l → I (DNS-lowercased)
                Arguments.of("acmedenta1.ca", Technique.HOMOGLYPH_ASCII),    // l → 1
                Arguments.of("xn--acmdental-i0h.ca", Technique.HOMOGLYPH_UNICODE)); // e → Cyrillic е
    }

    @ParameterizedTest(name = "{0} via {1}")
    @MethodSource("expectedCandidates")
    void producesExpectedCandidate(String domain, Technique technique) {
        Map<String, Permutation> byDomain = generateIndexed(BRAND, List.of());

        assertThat(byDomain).containsKey(domain);
        assertThat(byDomain.get(domain).technique()).isEqualTo(technique);
    }

    @Test
    void excludesPrimaryAndAllowlistedDomains() {
        Map<String, Permutation> byDomain =
                generateIndexed(BRAND, List.of("acmedental.com", "ACME-Dental.ca."));

        assertThat(byDomain).doesNotContainKeys("acmedental.ca", "acmedental.com", "acme-dental.ca");
        assertThat(byDomain).containsKey("acmedental.net");
    }

    @Test
    void outputIsDeterministicSortedAndDeduplicated() {
        List<Permutation> first = generator.generate(BRAND, List.of());
        List<Permutation> second = generator.generate(BRAND, List.of());

        assertThat(first).isEqualTo(second);
        assertThat(first).extracting(Permutation::domain).isSorted().doesNotHaveDuplicates();
    }

    @Test
    void everyDomainIsValidLdh() {
        assertThat(generator.generate(BRAND, List.of()))
                .allSatisfy(p -> assertThat(Arrays.stream(p.domain().split("\\.")))
                        .allMatch(DomainName::isValidLabel, "valid LDH label"));
    }

    @Test
    void neverEmitsInvalidHyphenPlacement() {
        assertThat(generator.generate("ab-cd.ca", List.of()))
                .extracting(Permutation::domain)
                .noneMatch(d -> d.startsWith("-") || d.contains("-.") || d.contains(".-"))
                .noneMatch(d -> d.startsWith("ab--"));
    }

    @Test
    void earliestTechniqueWinsOnCollision() {
        Map<String, Permutation> byDomain = generateIndexed(BRAND, List.of());

        // e→d is both a QWERTY neighbour and a bit-0 flip (0x65 ^ 0x01 = 0x64).
        assertThat(byDomain.get("acmeddntal.ca").technique()).isEqualTo(Technique.ADJACENT_KEY);
        // e→a is both a vowel swap and a bit-2 flip (0x65 ^ 0x04 = 0x61).
        assertThat(byDomain.get("acmedantal.ca").technique()).isEqualTo(Technique.VOWEL_SWAP);
    }

    @Test
    void unicodeCandidatesCarryBothForms() {
        Permutation p = generateIndexed(BRAND, List.of()).get("xn--acmdental-i0h.ca");

        assertThat(p.isIdn()).isTrue();
        assertThat(p.unicode()).isEqualTo("acmеdental.ca");
        assertThat(p.detail()).contains("U+0435");
    }

    @Test
    void handlesMultiLabelSuffix() {
        Map<String, Permutation> byDomain = generateIndexed("acme.co.uk", List.of());

        assertThat(byDomain).containsKeys("acm.co.uk", "acme-co-uk.com", "acmecouk.com", "acme-login.co.uk");
        assertThat(byDomain.keySet()).allMatch(d -> !d.equals("acme.co.uk"));
    }

    @Test
    void respectsEnabledTechniques() {
        PermutationGenerator onlyTlds = new PermutationGenerator(GeneratorConfig.defaults().withOnly(Technique.TLD_SWAP));

        assertThat(onlyTlds.generate(BRAND, List.of()))
                .extracting(Permutation::domain)
                .containsExactly("acmedental.co", "acmedental.com", "acmedental.info",
                        "acmedental.net", "acmedental.online", "acmedental.org", "acmedental.shop");
    }

    @ParameterizedTest
    @MethodSource("invalidDomains")
    void rejectsNonRegistrableInput(String input) {
        assertThatThrownBy(() -> generator.generate(input, List.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    static Stream<String> invalidDomains() {
        return Stream.of("localhost", ".ca", "acme.", "-acme.ca", "ac_me.ca");
    }
}
