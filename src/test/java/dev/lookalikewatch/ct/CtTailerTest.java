package dev.lookalikewatch.ct;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import org.junit.jupiter.api.Test;

class CtTailerTest {

    /** Source with a settable tree size; batch n yields one entry tagged with n. */
    static final class FakeSource implements CtSource {
        long treeSize;
        final List<Long> fetched = new ArrayList<>();

        @Override
        public String id() {
            return "log-1";
        }

        @Override
        public String description() {
            return "Fake log";
        }

        @Override
        public int batchSize() {
            return 256;
        }

        @Override
        public long verifiedTreeSize() {
            return treeSize;
        }

        @Override
        public List<CtEntry> batch(long batchIndex) {
            fetched.add(batchIndex);
            return List.of(new CtEntry("fake", batchIndex * 256, false, List.of("b" + batchIndex + ".example"),
                    "Test CA", Instant.EPOCH));
        }
    }

    static final class MemoryState implements CtStateStore {
        final Map<String, Long> next = new HashMap<>();

        @Override
        public OptionalLong nextIndex(String id) {
            return next.containsKey(id) ? OptionalLong.of(next.get(id)) : OptionalLong.empty();
        }

        @Override
        public void saveNextIndex(String id, String description, long nextIndex) {
            next.put(id, nextIndex);
        }
    }

    private final FakeSource source = new FakeSource();
    private final MemoryState state = new MemoryState();
    private final List<CtEntry> seen = new ArrayList<>();

    private CtTailer tailer(int maxPerPoll, long maxLag) {
        return new CtTailer(source, state, maxPerPoll, maxLag);
    }

    @Test
    void firstPollStartsAtCurrentEndWithoutBackfill() throws Exception {
        source.treeSize = 10 * 256 + 100;

        CtTailer.PollResult r = tailer(100, 1000).poll(seen::add);

        assertThat(r.processedBatches()).isZero();
        assertThat(source.fetched).isEmpty();
        assertThat(state.next).containsEntry("log-1", 10L * 256);
    }

    @Test
    void processesOnlyFullTilesAndWaitsForPartialOnes() throws Exception {
        source.treeSize = 10 * 256 + 100;
        CtTailer tailer = tailer(100, 1000);
        tailer.poll(seen::add);

        source.treeSize = 12 * 256 + 255; // tiles 10 and 11 now full, 12 partial
        CtTailer.PollResult r = tailer.poll(seen::add);

        assertThat(source.fetched).containsExactly(10L, 11L);
        assertThat(r.nextIndex()).isEqualTo(12L * 256);
        assertThat(seen).extracting(CtEntry::index).containsExactly(10L * 256, 11L * 256);
    }

    @Test
    void resumesFromSavedPositionAfterRestart() throws Exception {
        state.next.put("log-1", 3L * 256);
        source.treeSize = 5 * 256;

        tailer(100, 1000).poll(seen::add);

        assertThat(source.fetched).containsExactly(3L, 4L);
        assertThat(state.next).containsEntry("log-1", 5L * 256);
    }

    @Test
    void capsTilesPerPoll() throws Exception {
        state.next.put("log-1", 0L);
        source.treeSize = 50 * 256;

        CtTailer.PollResult r = tailer(4, 1000).poll(seen::add);

        assertThat(r.processedBatches()).isEqualTo(4);
        assertThat(state.next).containsEntry("log-1", 4L * 256);
    }

    @Test
    void skipsAheadWhenTooFarBehind() throws Exception {
        state.next.put("log-1", 0L);
        source.treeSize = 1000 * 256;

        tailer(100, 10).poll(seen::add);

        assertThat(source.fetched.get(0)).isEqualTo(990L);
    }

    @Test
    void realignsAnUnalignedSavedPosition() throws Exception {
        state.next.put("log-1", 3L * 256 + 17);
        source.treeSize = 4 * 256;

        tailer(100, 1000).poll(seen::add);

        assertThat(source.fetched).containsExactly(3L);
    }
}
