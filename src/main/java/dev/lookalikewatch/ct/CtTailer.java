package dev.lookalikewatch.ct;

import java.io.IOException;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Follows one {@link CtSource}. Only whole batches strictly below the verified tree size are
 * fetched: a high-volume log fills a 256-entry tile within seconds, so waiting is cheaper than
 * repeatedly downloading partial tiles. Progress is saved after every batch.
 */
public final class CtTailer {

    private static final Logger log = LoggerFactory.getLogger(CtTailer.class);

    /** @param processedBatches batches handled in this poll; {@code entries} parsed certificates */
    public record PollResult(long treeSize, long nextIndex, int processedBatches, int entries) {
    }

    private final CtSource source;
    private final CtStateStore state;
    private final int maxBatchesPerPoll;
    private final long maxLagBatches;

    public CtTailer(CtSource source, CtStateStore state, int maxBatchesPerPoll, long maxLagBatches) {
        this.source = source;
        this.state = state;
        this.maxBatchesPerPoll = maxBatchesPerPoll;
        this.maxLagBatches = maxLagBatches;
    }

    public CtSource source() {
        return source;
    }

    public PollResult poll(Consumer<CtEntry> handler) throws IOException {
        long treeSize = source.verifiedTreeSize();
        int width = source.batchSize();
        long completeBatches = treeSize / width;

        long next = state.nextIndex(source.id()).orElse(-1);
        if (next < 0) {
            // First sight of this log: start at the current end, no backfill.
            next = completeBatches * width;
            state.saveNextIndex(source.id(), source.description(), next);
            log.info("CT: following {} from index {} (tree size {})", source.description(), next, treeSize);
        }
        if (next % width != 0) {
            next -= next % width; // stored positions are always batch-aligned; repair if not
        }
        long batch = next / width;
        if (completeBatches - batch > maxLagBatches) {
            long skipTo = completeBatches - maxLagBatches;
            log.warn("CT: {} is {} batches behind; skipping ahead to batch {}",
                    source.description(), completeBatches - batch, skipTo);
            batch = skipTo;
        }

        int processed = 0;
        int entries = 0;
        while (batch < completeBatches && processed < maxBatchesPerPoll) {
            for (CtEntry entry : source.batch(batch)) {
                handler.accept(entry);
                entries++;
            }
            batch++;
            processed++;
            state.saveNextIndex(source.id(), source.description(), batch * width);
        }
        return new PollResult(treeSize, batch * width, processed, entries);
    }
}
