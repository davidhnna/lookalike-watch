package dev.lookalikewatch.ct;

import static org.assertj.core.api.Assertions.assertThat;

import dev.lookalikewatch.match.BrandProfile;
import dev.lookalikewatch.match.Match;
import dev.lookalikewatch.match.SimilarityMatcher;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Talks to the real CT ecosystem: Chrome's log list and a live Let's Encrypt tiled log. Excluded
 * from {@code ./gradlew test}; run with {@code ./gradlew liveTest}. Also writes the raw responses to
 * {@code build/ct-fixtures/} so they can be checked in as offline test fixtures.
 */
@Tag("live")
class CtLiveTest {

    private static final String USER_AGENT = "lookalike-watch-tests/0.1 (+https://github.com/davidhnna/lookalike-watch)";

    @Test
    void tailsLiveLetsEncryptLogAndFlagsMatches() throws Exception {
        HttpFetcher http = new HttpFetcher(USER_AGENT, Duration.ofSeconds(30));
        Path fixtures = Files.createDirectories(Path.of("build", "ct-fixtures"));

        byte[] logListJson = http.get("https://www.gstatic.com/ct/log_list/v3/log_list.json");
        Files.write(fixtures.resolve("log_list.json"), logListJson);
        List<CtLog> selected = LogList.select(LogList.parseTiledLogs(logListJson),
                "Let's Encrypt", Instant.now(), Duration.ofDays(90), 1);
        assertThat(selected).as("a usable Let's Encrypt tiled log").hasSize(1);
        CtLog ctLog = selected.get(0);
        System.out.println("Live log: " + ctLog.description() + " " + ctLog.monitoringUrl());

        StaticCtSource source = new StaticCtSource(ctLog, http);
        byte[] rawCheckpoint = source.rawCheckpoint();
        Checkpoint checkpoint = CheckpointVerifier.forLog(ctLog).verify(Checkpoint.parse(rawCheckpoint));
        long fullTiles = checkpoint.treeSize() / StaticCtSource.TILE_WIDTH;
        assertThat(fullTiles).isGreaterThan(2);
        Files.write(fixtures.resolve("checkpoint"), rawCheckpoint);
        Files.writeString(fixtures.resolve("log.txt"), String.join("\n",
                ctLog.description(), ctLog.logId(), ctLog.key(), ctLog.submissionUrl(), ctLog.monitoringUrl(),
                Long.toString(fullTiles - 1)) + "\n");
        Files.write(fixtures.resolve("tile.bin"), source.rawDataTile(fullTiles - 1));

        // Start two tiles back from the end and let the real tailer consume them.
        CtStateStore state = new CtStateStore() {
            long next = (fullTiles - 2) * StaticCtSource.TILE_WIDTH;

            @Override
            public OptionalLong nextIndex(String id) {
                return OptionalLong.of(next);
            }

            @Override
            public void saveNextIndex(String id, String description, long nextIndex) {
                next = nextIndex;
            }
        };
        List<CtEntry> entries = new ArrayList<>();
        CtTailer.PollResult result = new CtTailer(source, state, 2, 1000).poll(entries::add);

        assertThat(result.processedBatches()).isEqualTo(2);
        assertThat(entries).as("parsed certificates").hasSizeGreaterThan(400);
        assertThat(entries).allSatisfy(e -> assertThat(e.issuer()).isNotBlank());
        long withNames = entries.stream().filter(e -> !e.dnsNames().isEmpty()).count();
        assertThat(withNames).isGreaterThan(400);

        // "mail" is a label in a large share of certificates (mail.example.com), so a brand named
        // mail.com is guaranteed to produce brand-in-subdomain matches from live data.
        BrandProfile commonWord = BrandProfile.of(1, "mail.com", List.of(), List.of());
        SimilarityMatcher matcher = new SimilarityMatcher();
        List<Match> matches = entries.stream()
                .flatMap(e -> e.dnsNames().stream())
                .map(n -> matcher.match(n, commonWord))
                .flatMap(Optional::stream)
                .toList();
        System.out.println("Live entries: " + entries.size() + ", matches for test brand mail.com: " + matches.size());
        matches.stream().limit(5).forEach(m -> System.out.println("  " + m.domain() + " -> " + m.reason()));
        assertThat(matches).isNotEmpty();
    }
}
