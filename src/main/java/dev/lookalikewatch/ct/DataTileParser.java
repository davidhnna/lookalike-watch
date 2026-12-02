package dev.lookalikewatch.ct;

import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses a Static CT API data tile: a concatenation of {@code TileLeaf} structures.
 *
 * <pre>
 * struct {
 *     TimestampedEntry timestamped_entry;        // RFC 6962 §3.4
 *     select (entry_type) {
 *         case x509_entry: Empty;
 *         case precert_entry: ASN.1Cert pre_certificate;
 *     };
 *     Fingerprint certificate_chain&lt;0..2^16-1&gt;;
 * } TileLeaf;
 * </pre>
 *
 * Every length is bounds-checked; anything inconsistent fails the whole tile rather than
 * producing a half-parsed entry.
 */
public final class DataTileParser {

    /** Raw leaf: {@code certificateDer} is the X.509 certificate or the precertificate. */
    public record TileLeaf(long index, long timestampMillis, boolean precertificate, byte[] certificateDer) {
    }

    private static final int X509_ENTRY = 0;
    private static final int PRECERT_ENTRY = 1;
    private static final int EXT_LEAF_INDEX = 0;

    private DataTileParser() {
    }

    /**
     * @param firstIndex leaf index of the first entry ({@code tileIndex * 256})
     * @param expected   number of entries the tile must contain (256 for a full tile)
     */
    public static List<TileLeaf> parse(byte[] tile, long firstIndex, int expected) {
        ByteBuffer in = ByteBuffer.wrap(tile);
        List<TileLeaf> leaves = new ArrayList<>(expected);
        try {
            while (in.hasRemaining()) {
                long index = firstIndex + leaves.size();
                leaves.add(readLeaf(in, index));
            }
        } catch (BufferUnderflowException e) {
            throw new MalformedCtDataException("data tile truncated at entry " + leaves.size());
        }
        if (leaves.size() != expected) {
            throw new MalformedCtDataException("data tile has " + leaves.size() + " entries, expected " + expected);
        }
        return List.copyOf(leaves);
    }

    private static TileLeaf readLeaf(ByteBuffer in, long expectedIndex) {
        long timestamp = in.getLong();
        int type = Short.toUnsignedInt(in.getShort());
        byte[] cert;
        boolean precert;
        switch (type) {
            case X509_ENTRY -> {
                cert = opaque24(in);
                precert = false;
            }
            case PRECERT_ENTRY -> {
                skip(in, 32);            // issuer_key_hash
                skip(in, uint24(in));    // tbs_certificate (the full precert below is easier to parse)
                cert = null;
                precert = true;
            }
            default -> throw new MalformedCtDataException("unknown entry_type " + type + " at index " + expectedIndex);
        }
        checkLeafIndex(opaque16(in), expectedIndex);
        if (precert) {
            cert = opaque24(in);
        }
        int chainBytes = Short.toUnsignedInt(in.getShort());
        if (chainBytes % 32 != 0) {
            throw new MalformedCtDataException("certificate_chain length " + chainBytes + " not a multiple of 32");
        }
        skip(in, chainBytes);
        return new TileLeaf(expectedIndex, timestamp, precert, cert);
    }

    /** CtExtensions must carry leaf_index (uint40) equal to the entry's position in the log. */
    private static void checkLeafIndex(byte[] extensions, long expectedIndex) {
        ByteBuffer ext = ByteBuffer.wrap(extensions);
        while (ext.hasRemaining()) {
            int extType = Byte.toUnsignedInt(ext.get());
            byte[] data = opaque16(ext);
            if (extType == EXT_LEAF_INDEX) {
                if (data.length != 5) {
                    throw new MalformedCtDataException("leaf_index extension has length " + data.length);
                }
                long leafIndex = 0;
                for (byte b : data) {
                    leafIndex = (leafIndex << 8) | Byte.toUnsignedInt(b);
                }
                if (leafIndex != expectedIndex) {
                    throw new MalformedCtDataException("leaf_index " + leafIndex + " where " + expectedIndex + " expected");
                }
                return;
            }
        }
        throw new MalformedCtDataException("entry " + expectedIndex + " has no leaf_index extension");
    }

    private static int uint24(ByteBuffer in) {
        return (Byte.toUnsignedInt(in.get()) << 16) | (Byte.toUnsignedInt(in.get()) << 8) | Byte.toUnsignedInt(in.get());
    }

    private static byte[] opaque24(ByteBuffer in) {
        return read(in, uint24(in));
    }

    private static byte[] opaque16(ByteBuffer in) {
        return read(in, Short.toUnsignedInt(in.getShort()));
    }

    private static byte[] read(ByteBuffer in, int length) {
        if (length > in.remaining()) {
            throw new BufferUnderflowException();
        }
        byte[] out = new byte[length];
        in.get(out);
        return out;
    }

    private static void skip(ByteBuffer in, int length) {
        if (length > in.remaining()) {
            throw new BufferUnderflowException();
        }
        in.position(in.position() + length);
    }
}
