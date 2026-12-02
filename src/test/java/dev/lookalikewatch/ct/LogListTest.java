package dev.lookalikewatch.ct;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class LogListTest {

    private static final String JSON = """
            {"version":"98.9","operators":[
              {"name":"Let's Encrypt","logs":[],"tiled_logs":[
                %s, %s, %s, %s
              ]},
              {"name":"Geomys","tiled_logs":[%s]}
            ]}
            """.formatted(
            log("Let's Encrypt Sycamore2026h2", "usable", "2026-06-18", "2026-12-17"),
            log("Let's Encrypt Sycamore2027h1", "usable", "2026-12-17", "2027-06-18"),
            log("Let's Encrypt Willow2027h1", "usable", "2026-12-16", "2027-06-17"),
            log("Let's Encrypt Sycamore2028h1", "qualified", "2027-12-16", "2028-06-14"),
            log("Geomys Tuscolo2027h1", "usable", "2027-01-01", "2027-07-01"));

    private static String log(String description, String state, String start, String end) {
        return """
                {"description":"%s","log_id":"id-%s","key":"k","submission_url":"https://log.example/%s/",
                 "monitoring_url":"https://mon.example/%s/","mmd":60,"state":{"%s":{"timestamp":"2026-01-01T00:00:00Z"}},
                 "temporal_interval":{"start_inclusive":"%sT00:00:00Z","end_exclusive":"%sT00:00:00Z"}}
                """.formatted(description, description, description, description, state, start, end);
    }

    private static List<CtLog> logs() throws Exception {
        return LogList.parseTiledLogs(JSON.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void parsesTiledLogsAcrossOperators() throws Exception {
        List<CtLog> logs = logs();

        assertThat(logs).hasSize(5);
        assertThat(logs.get(1).operator()).isEqualTo("Let's Encrypt");
        assertThat(logs.get(1).state()).isEqualTo("usable");
        assertThat(logs.get(1).monitoringUrl()).isEqualTo("https://mon.example/Let's Encrypt Sycamore2027h1/");
        assertThat(logs.get(3).state()).isEqualTo("qualified");
    }

    @Test
    void picksTheShardTodaysCertificatesExpireInto() throws Exception {
        Instant now = Instant.parse("2026-11-28T00:00:00Z"); // + 90d = 2027-02-26

        List<CtLog> picked = LogList.select(logs(), "Let's Encrypt", now, Duration.ofDays(90), 1);

        assertThat(picked).extracting(CtLog::description).containsExactly("Let's Encrypt Sycamore2027h1");
    }

    @Test
    void canFollowSeveralLogsAndNeverPicksNonUsableOrOtherOperators() throws Exception {
        Instant now = Instant.parse("2026-11-28T00:00:00Z");

        List<CtLog> picked = LogList.select(logs(), "Let's Encrypt", now, Duration.ofDays(90), 5);

        assertThat(picked).extracting(CtLog::description)
                .containsExactly("Let's Encrypt Sycamore2027h1", "Let's Encrypt Willow2027h1");
    }

    @Test
    void emptyWhenNoShardCoversTheDate() throws Exception {
        Instant now = Instant.parse("2030-01-01T00:00:00Z");

        assertThat(LogList.select(logs(), "Let's Encrypt", now, Duration.ofDays(90), 1)).isEmpty();
    }
}
