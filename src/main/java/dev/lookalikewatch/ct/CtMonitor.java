package dev.lookalikewatch.ct;

import dev.lookalikewatch.config.LookalikeProperties;
import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

/**
 * Background loop: refresh the log selection daily, poll each selected log, back off on errors.
 * Runs on its own thread so slow logs never block the DNS scheduler.
 */
@Component
public class CtMonitor implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(CtMonitor.class);
    private static final Duration LOG_LIST_REFRESH = Duration.ofHours(24);
    private static final Duration MAX_BACKOFF = Duration.ofMinutes(5);

    private final LookalikeProperties.Ct config;
    private final HttpFetcher http;
    private final CtStateStore state;
    private final CtMatchRecorder recorder;
    private final Clock clock;
    private final Map<String, CtTailer> tailers = new ConcurrentHashMap<>();

    private volatile boolean running;
    private Thread thread;
    private Instant logListFetchedAt = Instant.EPOCH;

    public CtMonitor(LookalikeProperties properties, HttpFetcher http, CtStateStore state,
                     CtMatchRecorder recorder, Clock clock) {
        this.config = properties.ct();
        this.http = http;
        this.state = state;
        this.recorder = recorder;
        this.clock = clock;
    }

    @Override
    public void start() {
        if (!config.enabled()) {
            log.info("CT monitor disabled (lookalike.ct.enabled=false)");
            return;
        }
        running = true;
        thread = Thread.ofPlatform().name("ct-monitor").daemon().start(this::loop);
    }

    @Override
    public void stop() {
        running = false;
        if (thread != null) {
            thread.interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    private void loop() {
        Duration backoff = Duration.ofSeconds(1);
        while (running) {
            Duration wait = config.pollInterval();
            try {
                refreshLogsIfDue();
                pollAll();
                backoff = Duration.ofSeconds(1);
            } catch (IOException | RuntimeException e) {
                wait = backoff;
                log.warn("CT poll failed ({}); retrying in {}s", e.toString(), backoff.toSeconds());
                backoff = backoff.multipliedBy(2).compareTo(MAX_BACKOFF) > 0 ? MAX_BACKOFF : backoff.multipliedBy(2);
            }
            try {
                Thread.sleep(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    private void refreshLogsIfDue() throws IOException {
        Instant now = clock.instant();
        if (!tailers.isEmpty() && now.isBefore(logListFetchedAt.plus(LOG_LIST_REFRESH))) {
            return;
        }
        List<CtLog> selected = LogList.select(LogList.parseTiledLogs(http.get(config.logListUrl())),
                config.operator(), now, config.expiryLookahead(), config.logCount());
        logListFetchedAt = now;
        if (selected.isEmpty()) {
            throw new IOException("no usable tiled log from '" + config.operator() + "' covers " + now.plus(config.expiryLookahead()));
        }
        List<String> keep = new ArrayList<>();
        for (CtLog ctLog : selected) {
            keep.add(ctLog.logId());
            tailers.computeIfAbsent(ctLog.logId(), id -> {
                log.info("CT: selected {} ({})", ctLog.description(), ctLog.monitoringUrl());
                return new CtTailer(new StaticCtSource(ctLog, http), state,
                        config.maxTilesPerPoll(), config.maxLagTiles());
            });
        }
        tailers.keySet().retainAll(keep);
    }

    private void pollAll() throws IOException {
        var handler = recorder.handlerForCurrentBrands();
        for (CtTailer tailer : tailers.values()) {
            CtTailer.PollResult r = tailer.poll(handler);
            if (r.processedBatches() > 0) {
                log.info("CT: {} processed {} tiles, {} certificates; next index {} of {}",
                        tailer.source().description(), r.processedBatches(), r.entries(), r.nextIndex(), r.treeSize());
            }
        }
    }
}
