package dev.lookalikewatch.ct;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class TilePathTest {

    @ParameterizedTest
    @CsvSource({
            "0,       000",
            "5,       005",
            "999,     999",
            "1000,    x001/000",
            "1234067, x001/x234/067",   // example from the spec
            "4567890123, x004/x567/x890/123"
    })
    void encodesIndex(long n, String expected) {
        assertThat(TilePath.index(n)).isEqualTo(expected);
    }

    @Test
    void dataTilePath() {
        assertThat(TilePath.dataTile(1234067)).isEqualTo("tile/data/x001/x234/067");
    }

    @Test
    void rejectsNegative() {
        assertThatThrownBy(() -> TilePath.index(-1)).isInstanceOf(IllegalArgumentException.class);
    }
}
