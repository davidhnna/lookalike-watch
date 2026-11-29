package dev.lookalikewatch.dns;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class RateLimiterTest {

    /** Fake clock that advances only when the limiter sleeps or the test says so. */
    private static final class FakeTime {
        long now = 1_000;
        final List<Long> sleeps = new ArrayList<>();

        RateLimiter limiter(double qps) {
            return new RateLimiter(qps, () -> now, nanos -> {
                sleeps.add(nanos);
                now += nanos;
            });
        }
    }

    @Test
    void firstPermitIsImmediate() {
        FakeTime t = new FakeTime();
        t.limiter(10).acquire();
        assertThat(t.sleeps).isEmpty();
    }

    @Test
    void spacesConsecutiveCallsEvenly() {
        FakeTime t = new FakeTime();
        RateLimiter limiter = t.limiter(10); // 100 ms apart
        for (int i = 0; i < 4; i++) {
            limiter.acquire();
        }
        assertThat(t.sleeps).containsExactly(100_000_000L, 100_000_000L, 100_000_000L);
    }

    @Test
    void doesNotSleepWhenCallerIsAlreadySlowerThanTheRate() {
        FakeTime t = new FakeTime();
        RateLimiter limiter = t.limiter(10);
        limiter.acquire();
        t.now += 500_000_000L;
        limiter.acquire();
        t.now += 150_000_000L;
        limiter.acquire();
        assertThat(t.sleeps).isEmpty();
    }

    @Test
    void doesNotAccumulateBurstCreditWhileIdle() {
        FakeTime t = new FakeTime();
        RateLimiter limiter = t.limiter(10);
        limiter.acquire();
        t.now += 5_000_000_000L; // idle 5 s
        limiter.acquire();
        limiter.acquire();
        assertThat(t.sleeps).containsExactly(100_000_000L);
    }

    @Test
    void rejectsNonPositiveRate() {
        assertThatThrownBy(() -> new RateLimiter(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new RateLimiter(Double.NaN)).isInstanceOf(IllegalArgumentException.class);
    }
}
