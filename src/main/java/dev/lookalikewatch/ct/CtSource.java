package dev.lookalikewatch.ct;

import java.io.IOException;
import java.util.List;

/**
 * A Certificate Transparency log the tailer can follow. The tailer only ever asks for whole,
 * aligned batches below the verified tree size, so implementations can map a batch to whatever
 * the protocol offers: a data tile for Static CT API logs, a get-entries range for RFC 6962 logs.
 */
public interface CtSource {

    /** Stable identifier used as the resume-state key (the log ID for real logs). */
    String id();

    String description();

    /** Entries per batch; batch {@code n} covers indexes {@code [n*batchSize, (n+1)*batchSize)}. */
    int batchSize();

    /** Current tree size, after whatever verification the source performs. */
    long verifiedTreeSize() throws IOException;

    /**
     * Entries of one full batch, in index order. Entries that cannot be parsed are omitted, so the
     * result may be shorter than {@link #batchSize()}.
     */
    List<CtEntry> batch(long batchIndex) throws IOException;
}
