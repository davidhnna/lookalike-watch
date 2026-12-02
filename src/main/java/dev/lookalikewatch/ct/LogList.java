package dev.lookalikewatch.ct;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/** Parses Chrome's CT log list (v3 schema) and picks which tiled logs to follow. Pure. */
public final class LogList {

    private static final ObjectMapper JSON = new ObjectMapper();

    private LogList() {
    }

    /** All entries under {@code operators[].tiled_logs}. Logs without a temporal interval are skipped. */
    public static List<CtLog> parseTiledLogs(byte[] json) throws IOException {
        JsonNode root = JSON.readTree(json);
        List<CtLog> out = new ArrayList<>();
        for (JsonNode op : root.path("operators")) {
            String operator = op.path("name").asText();
            for (JsonNode log : op.path("tiled_logs")) {
                JsonNode interval = log.path("temporal_interval");
                if (interval.isMissingNode()) {
                    continue;
                }
                out.add(new CtLog(
                        operator,
                        log.path("description").asText(),
                        log.path("log_id").asText(),
                        log.path("key").asText(),
                        log.path("submission_url").asText(),
                        log.path("monitoring_url").asText(),
                        stateName(log.path("state")),
                        Instant.parse(interval.path("start_inclusive").asText()),
                        Instant.parse(interval.path("end_exclusive").asText())));
            }
        }
        return List.copyOf(out);
    }

    /**
     * Logs are sharded by certificate <em>expiry</em>. Certificates issued now expire roughly
     * {@code expiryLookahead} from now, so pick the operator's usable logs whose interval covers
     * that instant: those receive today's new certificates.
     */
    public static List<CtLog> select(List<CtLog> logs, String operator, Instant now, Duration expiryLookahead, int count) {
        Instant expiry = now.plus(expiryLookahead);
        return logs.stream()
                .filter(l -> l.operator().equalsIgnoreCase(operator))
                .filter(l -> l.state().equals("usable"))
                .filter(l -> l.coversExpiry(expiry))
                .sorted(Comparator.comparing(CtLog::description))
                .limit(count)
                .toList();
    }

    private static String stateName(JsonNode state) {
        Iterator<String> names = state.fieldNames();
        return names.hasNext() ? names.next() : "unknown";
    }
}
