package dev.lookalikewatch.dns;

import static dev.lookalikewatch.alert.AlertReason.GAINED_A;
import static dev.lookalikewatch.alert.AlertReason.GAINED_MX;
import static dev.lookalikewatch.alert.AlertReason.NEWLY_RESOLVING;
import static dev.lookalikewatch.alert.Severity.HIGH;
import static dev.lookalikewatch.alert.Severity.LOW;
import static dev.lookalikewatch.alert.Severity.MEDIUM;
import static org.assertj.core.api.Assertions.assertThat;

import dev.lookalikewatch.dns.ChangeDetector.Detection;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

class ChangeDetectorTest {

    private static final Instant T = Instant.parse("2026-11-28T00:00:00Z");

    // Shorthand states.
    private static final Observation NX = obs(DnsStatus.NXDOMAIN, false, false, false);
    private static final Observation NS_ONLY = obs(DnsStatus.NOERROR, false, false, true);
    private static final Observation A_ONLY = obs(DnsStatus.NOERROR, true, false, true);
    private static final Observation MX_ONLY = obs(DnsStatus.NOERROR, false, true, true);
    private static final Observation A_MX = obs(DnsStatus.NOERROR, true, true, true);
    private static final Observation EMPTY = obs(DnsStatus.NOERROR, false, false, false);
    private static final Observation TIMEOUT = obs(DnsStatus.TIMEOUT, true, true, true);

    private static Observation obs(DnsStatus status, boolean a, boolean mx, boolean ns) {
        return Observation.dns(1, T, status, a, mx, ns, a ? List.of("192.0.2.1") : List.of());
    }

    static Stream<Arguments> transitions() {
        return Stream.of(
                // previous, current, expected detections
                Arguments.of("first sight, parked", null, NS_ONLY, List.of(new Detection(NEWLY_RESOLVING, LOW))),
                Arguments.of("first sight, web", null, A_ONLY, List.of(new Detection(NEWLY_RESOLVING, MEDIUM))),
                Arguments.of("first sight, mail", null, A_MX, List.of(new Detection(NEWLY_RESOLVING, HIGH))),
                Arguments.of("registered since last run", NX, A_ONLY, List.of(new Detection(NEWLY_RESOLVING, MEDIUM))),
                Arguments.of("empty answer counts as not resolving", EMPTY, NS_ONLY, List.of(new Detection(NEWLY_RESOLVING, LOW))),
                Arguments.of("still nothing", NX, NX, List.of()),
                Arguments.of("never existed", null, NX, List.of()),
                Arguments.of("unchanged", A_MX, A_MX, List.of()),
                Arguments.of("parked gains MX", NS_ONLY, MX_ONLY, List.of(new Detection(GAINED_MX, HIGH))),
                Arguments.of("web gains MX", A_ONLY, A_MX, List.of(new Detection(GAINED_MX, HIGH))),
                Arguments.of("parked gains A", NS_ONLY, A_ONLY, List.of(new Detection(GAINED_A, MEDIUM))),
                Arguments.of("parked gains both", NS_ONLY, A_MX,
                        List.of(new Detection(GAINED_MX, HIGH), new Detection(GAINED_A, MEDIUM))),
                Arguments.of("losing records is not alerted", A_MX, NS_ONLY, List.of()),
                Arguments.of("dropped off", A_MX, NX, List.of()),
                Arguments.of("timeout is never a transition", NX, TIMEOUT, List.of()),
                Arguments.of("timeout with no history", null, TIMEOUT, List.of()));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("transitions")
    void detects(String name, Observation previous, Observation current, List<Detection> expected) {
        assertThat(ChangeDetector.detect(Optional.ofNullable(previous), current)).isEqualTo(expected);
    }
}
