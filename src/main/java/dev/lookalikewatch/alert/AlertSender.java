package dev.lookalikewatch.alert;

/** Delivers alerts. Throw to signal failure; the alert is then retried on the next run. */
public interface AlertSender {

    /** Stable channel name, part of the alert dedupe key (e.g. {@code dry-run}, {@code discord}). */
    String channel();

    void send(Alert alert);
}
