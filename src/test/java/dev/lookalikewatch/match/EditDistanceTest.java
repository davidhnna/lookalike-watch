package dev.lookalikewatch.match;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class EditDistanceTest {

    @ParameterizedTest
    @CsvSource({
            "acmedental, acmedental, 0",
            "acmedental, acmedetnal, 1",   // transposition counts once
            "acmedental, acmdental,  1",
            "acmedental, acmeddental, 1",
            "acmedental, acmedwntal, 1",
            "acmedental, accidental, 2",
            "'',         abc,        3",
            "ca,         abc,        3"    // OSA: no edit of a transposed pair
    })
    void distance(String a, String b, int expected) {
        assertThat(EditDistance.damerauLevenshtein(a, b)).isEqualTo(expected);
        assertThat(EditDistance.damerauLevenshtein(b, a)).isEqualTo(expected);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "acmedwntal  | acmedental | 'e'→'w'",
            "acmedetnal  | acmedental | transposed 'nt'→'tn'",
            "acmeddental | acmedental | extra 'd'",
            "acmdental   | acmedental | missing 'e'"
    })
    void describesSingleEdit(String candidate, String target, String expected) {
        assertThat(EditDistance.describeSingleEdit(candidate, target)).isEqualTo(expected);
    }
}
