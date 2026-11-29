package dev.lookalikewatch.ct;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Offline tests against real responses captured from Let's Encrypt's Sycamore2027h1 log by
 * {@code CtLiveTest}: a signed checkpoint and one full data tile. See
 * {@code src/test/resources/ct/README.md}.
 */
class RealTileFixtureTest {

    private static CtLog log;
    private static long tileIndex;
    private static byte[] checkpoint;
    private static byte[] tile;

    @BeforeAll
    static void load() throws IOException {
        String[] meta = new String(resource("log.txt"), StandardCharsets.UTF_8).split("\n");
        log = new CtLog("Let's Encrypt", meta[0], meta[1], meta[2], meta[3], meta[4], "usable", null, null);
        tileIndex = Long.parseLong(meta[5].strip());
        checkpoint = resource("checkpoint");
        tile = resource("tile.bin");
    }

    private static byte[] resource(String name) throws IOException {
        try (InputStream in = RealTileFixtureTest.class.getResourceAsStream("/ct/" + name)) {
            if (in == null) {
                throw new IOException("missing fixture /ct/" + name);
            }
            return in.readAllBytes();
        }
    }

    @Test
    void realCheckpointSignatureVerifies() {
        Checkpoint cp = CheckpointVerifier.forLog(log).verify(Checkpoint.parse(checkpoint));

        assertThat(cp.origin()).isEqualTo(log.origin());
        assertThat(cp.treeSize()).isGreaterThan((tileIndex + 1) * StaticCtSource.TILE_WIDTH - 1);
    }

    @Test
    void realCheckpointWithFlippedByteFailsVerification() {
        byte[] tampered = checkpoint.clone();
        int sizeLine = new String(tampered, StandardCharsets.UTF_8).indexOf('\n') + 1;
        tampered[sizeLine] = (byte) (tampered[sizeLine] == '9' ? '8' : tampered[sizeLine] + 1);

        assertThatThrownBy(() -> CheckpointVerifier.forLog(log).verify(Checkpoint.parse(tampered)))
                .isInstanceOf(MalformedCtDataException.class);
    }

    @Test
    void realTileParsesIntoFullTileWithContiguousIndexes() {
        List<DataTileParser.TileLeaf> leaves =
                DataTileParser.parse(tile, tileIndex * StaticCtSource.TILE_WIDTH, StaticCtSource.TILE_WIDTH);

        assertThat(leaves).hasSize(256);
        for (int i = 0; i < leaves.size(); i++) {
            assertThat(leaves.get(i).index()).isEqualTo(tileIndex * 256 + i);
        }
    }

    @Test
    void realCertificatesYieldNamesAndIssuer() {
        List<CtEntry> entries = DataTileParser.parse(tile, tileIndex * 256, 256).stream()
                .map(leaf -> CertificateNames.extract("fixture", leaf))
                .flatMap(Optional::stream)
                .toList();

        assertThat(entries).hasSizeGreaterThan(250);
        assertThat(entries).allSatisfy(e -> {
            assertThat(e.dnsNames()).isNotEmpty();
            assertThat(e.notBefore()).isNotNull();
        });
        assertThat(entries).anySatisfy(e -> assertThat(e.issuer()).startsWith("Let's Encrypt"));
    }

    @Test
    void truncatedRealTileIsRejected() {
        byte[] cut = Arrays.copyOf(tile, tile.length / 2);

        assertThatThrownBy(() -> DataTileParser.parse(cut, tileIndex * 256, 256))
                .isInstanceOf(MalformedCtDataException.class);
    }
}
