package dev.lookalikewatch.dns;

import java.util.function.LongSupplier;

/** Evenly spaces calls to at most {@code permitsPerSecond}. No bursting. Thread-safe. */
public final class RateLimiter {

    @FunctionalInterface
    public interface Sleeper {
        void sleepNanos(long nanos) throws InterruptedException;
    }

    private final long intervalNanos;
    private final LongSupplier nanoTime;
    private final Sleeper sleeper;
    private boolean started;
    private long nextFreeNanos;

    public RateLimiter(double permitsPerSecond) {
        this(permitsPerSecond, System::nanoTime,
                nanos -> Thread.sleep(nanos / 1_000_000, (int) (nanos % 1_000_000)));
    }

    public RateLimiter(double permitsPerSecond, LongSupplier nanoTime, Sleeper sleeper) {
        if (!(permitsPerSecond > 0)) {
            throw new IllegalArgumentException("permitsPerSecond must be > 0, got " + permitsPerSecond);
        }
        this.intervalNanos = (long) (1_000_000_000L / permitsPerSecond);
        this.nanoTime = nanoTime;
        this.sleeper = sleeper;
    }

    public synchronized void acquire() {
        long now = nanoTime.getAsLong();
        if (!started) {
            started = true;
            nextFreeNanos = now;
        }
        long wait = nextFreeNanos - now;
        if (wait > 0) {
            try {
                sleeper.sleepNanos(wait);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("Interrupted while rate limiting", e);
            }
        }
        nextFreeNanos = Math.max(now, nextFreeNanos) + intervalNanos;
    }
}
