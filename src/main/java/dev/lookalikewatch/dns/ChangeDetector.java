package dev.lookalikewatch.dns;

import dev.lookalikewatch.alert.AlertReason;
import dev.lookalikewatch.alert.Severity;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Decides which alert-worthy transitions happened between two observations. Pure. */
public final class ChangeDetector {

    public record Detection(AlertReason reason, Severity severity) {
    }

    private ChangeDetector() {
    }

    /**
     * @param previous last <em>conclusive</em> observation, if any
     * @param current  the observation just taken
     */
    public static List<Detection> detect(Optional<Observation> previous, Observation current) {
        if (!current.status().isConclusive() || !current.isResolving()) {
            return List.of();
        }
        Severity now = current.severity().orElseThrow();
        Observation prev = previous.filter(Observation::isResolving).orElse(null);
        if (prev == null) {
            return List.of(new Detection(AlertReason.NEWLY_RESOLVING, now));
        }
        List<Detection> out = new ArrayList<>(2);
        if (!prev.hasMx() && current.hasMx()) {
            out.add(new Detection(AlertReason.GAINED_MX, Severity.HIGH));
        }
        if (!prev.hasA() && current.hasA()) {
            out.add(new Detection(AlertReason.GAINED_A, Severity.MEDIUM));
        }
        return List.copyOf(out);
    }
}
