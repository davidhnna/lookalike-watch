package dev.lookalikewatch.match;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class SimilarityMatcherTest {

    private static final BrandProfile ACME_DENTAL =
            BrandProfile.of(1, "acmedental.ca", List.of("acme"), List.of("acmedental.com"));
    private static final BrandProfile SHORT_BRAND = BrandProfile.of(2, "acme.ca", List.of(), List.of());

    private final SimilarityMatcher matcher = new SimilarityMatcher();

    static Stream<Arguments> lookalikes() {
        return Stream.of(
                Arguments.of("acmedental.net", MatchKind.TLD_SWAP, "same name as acmedental.ca on .net"),
                Arguments.of("acmedental.on.ca", MatchKind.TLD_SWAP, "on .on.ca"),
                Arguments.of("acrnedental.ca", MatchKind.HOMOGLYPH, "rn→m homoglyph"),
                Arguments.of("acmedentai.ca", MatchKind.HOMOGLYPH, "i→l homoglyph"),
                Arguments.of("acmedenta1.ca", MatchKind.HOMOGLYPH, "1→l homoglyph"),
                Arguments.of("xn--acmdental-i0h.ca", MatchKind.HOMOGLYPH, "U+0435"),
                Arguments.of("acmédental.ca", MatchKind.HOMOGLYPH, "é→e"),
                Arguments.of("acme-dental.ca", MatchKind.HYPHENATION, "hyphenated acmedental.ca"),
                Arguments.of("acmedwntal.ca", MatchKind.EDIT_DISTANCE, "1 edit from acmedental.ca: 'e'→'w'"),
                Arguments.of("acmedetnal.ca", MatchKind.EDIT_DISTANCE, "transposed 'nt'→'tn'"),
                Arguments.of("acmdental.ca", MatchKind.EDIT_DISTANCE, "missing 'e'"),
                Arguments.of("acmeddental.com", MatchKind.EDIT_DISTANCE, "extra 'd'"),
                Arguments.of("acmedental-login.com", MatchKind.COMBOSQUAT, "'acmedental' + 'login'"),
                Arguments.of("*.acmedental-billing.shop", MatchKind.COMBOSQUAT, "'acmedental' + 'billing'"),
                Arguments.of("acme-invoice.net", MatchKind.COMBOSQUAT, "'acme' + 'invoice'"),
                Arguments.of("acmedentai-login.net", MatchKind.COMBOSQUAT, "+ 'login'"),
                Arguments.of("acmedentalclinic.co.uk", MatchKind.CONTAINS, "contains brand word 'acmedental'"),
                Arguments.of("acmedental.ca.evil.com", MatchKind.BRAND_IN_SUBDOMAIN, "subdomain of evil.com"),
                Arguments.of("secure.acrnedental.verify-account.io", MatchKind.BRAND_IN_SUBDOMAIN, "verify-account.io"));
    }

    @ParameterizedTest(name = "{0} → {1}")
    @MethodSource("lookalikes")
    void flagsLookalike(String hostname, MatchKind kind, String reasonFragment) {
        Match match = matcher.match(hostname, ACME_DENTAL).orElseThrow(() -> new AssertionError("no match for " + hostname));

        assertThat(match.kind()).isEqualTo(kind);
        assertThat(match.reason()).contains(reasonFragment);
        assertThat(match.score()).isBetween(0.0, 1.0);
    }

    /** False-positive traps: legitimate, owned or merely similar-looking names. */
    static Stream<String> notLookalikes() {
        return Stream.of(
                "acmedental.ca",            // the brand itself
                "ACMEDENTAL.CA.",           // ... in any case/with trailing dot
                "www.acmedental.ca",        // its subdomains
                "acmedental.com",           // allowlisted
                "login.acmedental.com",     // subdomain of allowlisted
                "dental.ca",                // shares a word
                "accidental.ca",            // real word, 2 edits away
                "acmetools.com",            // short keyword "acme" alone is not enough
                "academic.ca",
                "example.com",
                "localhost",
                "");
    }

    @ParameterizedTest(name = "[{index}] \"{0}\"")
    @MethodSource("notLookalikes")
    void ignores(String hostname) {
        assertThat(matcher.match(hostname, ACME_DENTAL)).isEmpty();
    }

    @Test
    void shortBrandsOnlyMatchExactHomoglyphOrCombosquatForms() {
        assertThat(kind("acme.com", SHORT_BRAND)).contains(MatchKind.TLD_SWAP);
        assertThat(kind("acrne.ca", SHORT_BRAND)).contains(MatchKind.HOMOGLYPH);
        assertThat(kind("acme-login.com", SHORT_BRAND)).contains(MatchKind.COMBOSQUAT);
        // One edit on a 4-letter name is a different word, not a typo.
        assertThat(kind("acne.ca", SHORT_BRAND)).isEmpty();
        assertThat(kind("acmetools.com", SHORT_BRAND)).isEmpty();
    }

    @Test
    void editThresholdIsConfigurable() {
        SimilarityMatcher loose = new SimilarityMatcher(
                new MatcherConfig(2, 5, 6, MatcherConfig.DEFAULT_SUSPICIOUS_WORDS));

        assertThat(loose.match("accidental.ca", ACME_DENTAL)).hasValueSatisfying(m -> {
            assertThat(m.kind()).isEqualTo(MatchKind.EDIT_DISTANCE);
            assertThat(m.reason()).startsWith("2 edits from acmedental.ca");
        });
    }

    @Test
    void reportsNormalizedAsciiDomain() {
        assertThat(matcher.match("*.ACRNEDENTAL.ca.", ACME_DENTAL)).map(Match::domain).contains("acrnedental.ca");
    }

    @Test
    void brandContainingConfusableSequenceStillExplainsTheMatch() {
        BrandProfile corner = BrandProfile.of(3, "cornerdental.ca", List.of(), List.of());

        assertThat(matcher.match("comerdental.ca", corner)).hasValueSatisfying(m -> {
            assertThat(m.kind()).isEqualTo(MatchKind.HOMOGLYPH);
            assertThat(m.reason()).contains("m→rn");
        });
    }

    private Optional<MatchKind> kind(String hostname, BrandProfile brand) {
        return matcher.match(hostname, brand).map(Match::kind);
    }
}
