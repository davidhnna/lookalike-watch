package dev.lookalikewatch.ct;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Framing tests on hand-built tiles. Real-log tiles are covered by {@code RealTileFixtureTest}. */
class DataTileParserTest {

    /** Builds TileLeaf bytes per static-ct-api; certificate bytes are opaque to the parser. */
    static final class TileBuilder {
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        TileBuilder x509(long leafIndex, byte[] cert, int chainEntries) {
            putLong(1_700_000_000_000L);
            putU16(0);
            putOpaque24(cert);
            putExtensions(leafIndex);
            putChain(chainEntries);
            return this;
        }

        TileBuilder precert(long leafIndex, byte[] tbs, byte[] precert, int chainEntries) {
            putLong(1_700_000_000_001L);
            putU16(1);
            out.writeBytes(new byte[32]); // issuer_key_hash
            putOpaque24(tbs);
            putExtensions(leafIndex);
            putOpaque24(precert);
            putChain(chainEntries);
            return this;
        }

        TileBuilder raw(byte[] bytes) {
            out.writeBytes(bytes);
            return this;
        }

        byte[] build() {
            return out.toByteArray();
        }

        private void putExtensions(long leafIndex) {
            ByteBuffer ext = ByteBuffer.allocate(1 + 2 + 5);
            ext.put((byte) 0).putShort((short) 5);
            for (int shift = 32; shift >= 0; shift -= 8) {
                ext.put((byte) (leafIndex >>> shift));
            }
            putU16(ext.capacity());
            out.writeBytes(ext.array());
        }

        private void putChain(int entries) {
            putU16(entries * 32);
            out.writeBytes(new byte[entries * 32]);
        }

        private void putLong(long v) {
            out.writeBytes(ByteBuffer.allocate(8).putLong(v).array());
        }

        private void putU16(int v) {
            out.write(v >>> 8);
            out.write(v);
        }

        private void putOpaque24(byte[] b) {
            out.write(b.length >>> 16);
            out.write(b.length >>> 8);
            out.write(b.length);
            out.writeBytes(b);
        }
    }

    private static final byte[] CERT_A = {0x30, 0x01, 0x0A};
    private static final byte[] CERT_B = {0x30, 0x02, 0x0B, 0x0C};

    @Test
    void parsesMixedX509AndPrecertEntries() {
        byte[] tile = new TileBuilder()
                .x509(512, CERT_A, 2)
                .precert(513, new byte[] {1, 2, 3}, CERT_B, 1)
                .build();

        List<DataTileParser.TileLeaf> leaves = DataTileParser.parse(tile, 512, 2);

        assertThat(leaves).hasSize(2);
        assertThat(leaves.get(0).index()).isEqualTo(512);
        assertThat(leaves.get(0).precertificate()).isFalse();
        assertThat(leaves.get(0).certificateDer()).isEqualTo(CERT_A);
        assertThat(leaves.get(1).index()).isEqualTo(513);
        assertThat(leaves.get(1).precertificate()).isTrue();
        assertThat(leaves.get(1).certificateDer()).isEqualTo(CERT_B); // the full precert, not the TBS
    }

    @Test
    void handlesLeafIndexesBeyond32Bits() {
        long big = 5_000_000_000L;
        byte[] tile = new TileBuilder().x509(big, CERT_A, 0).build();

        assertThat(DataTileParser.parse(tile, big, 1).get(0).index()).isEqualTo(big);
    }

    @Test
    void rejectsLeafIndexMismatch() {
        byte[] tile = new TileBuilder().x509(7, CERT_A, 0).build();

        assertThatThrownBy(() -> DataTileParser.parse(tile, 8, 1))
                .isInstanceOf(MalformedCtDataException.class)
                .hasMessageContaining("leaf_index 7");
    }

    @Test
    void rejectsTruncatedTile() {
        byte[] full = new TileBuilder().x509(0, CERT_A, 1).x509(1, CERT_B, 1).build();
        byte[] cut = Arrays.copyOf(full, full.length - 5);

        assertThatThrownBy(() -> DataTileParser.parse(cut, 0, 2))
                .isInstanceOf(MalformedCtDataException.class)
                .hasMessageContaining("truncated");
    }

    @Test
    void rejectsLengthPrefixLargerThanTile() {
        byte[] tile = new TileBuilder().raw(new byte[] {0, 0, 0, 0, 0, 0, 0, 0, 0, 0, (byte) 0xFF, (byte) 0xFF, (byte) 0xFF}).build();

        assertThatThrownBy(() -> DataTileParser.parse(tile, 0, 1)).isInstanceOf(MalformedCtDataException.class);
    }

    @Test
    void rejectsWrongEntryCount() {
        byte[] tile = new TileBuilder().x509(0, CERT_A, 0).build();

        assertThatThrownBy(() -> DataTileParser.parse(tile, 0, 256))
                .isInstanceOf(MalformedCtDataException.class)
                .hasMessageContaining("1 entries, expected 256");
    }

    @Test
    void rejectsUnknownEntryType() {
        byte[] tile = new TileBuilder().raw(ByteBuffer.allocate(10).putLong(1).putShort((short) 7).array()).build();

        assertThatThrownBy(() -> DataTileParser.parse(tile, 0, 1))
                .isInstanceOf(MalformedCtDataException.class)
                .hasMessageContaining("entry_type 7");
    }
}
