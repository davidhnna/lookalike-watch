package dev.lookalikewatch.alert;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Dry-run delivery: logs the alert instead of sending it anywhere. Active with the {@code dry-run} profile. */
public class LoggingAlertSender implements AlertSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingAlertSender.class);

    @Override
    public String channel() {
        return "dry-run";
    }

    @Override
    public void send(Alert alert) {
        log.info("DRY-RUN ALERT {}", alert.summary());
    }
}
