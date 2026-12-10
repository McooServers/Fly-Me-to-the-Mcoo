package dev.flymetothemcoo.core.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class ControlRateLimiterTest {
    private static final long MILLIS = 1_000_000L;
    private static final long SECOND = 1_000 * MILLIS;
    private static final long LOG_INTERVAL = 5 * SECOND;

    @Test
    void allowsExactlyTwentyFivePacketsPerRollingSecond() {
        AtomicLong clock = new AtomicLong();
        ControlRateLimiter limiter = new ControlRateLimiter(clock::get);
        UUID player = UUID.randomUUID();
        for (int i = 0; i < ControlRateLimiter.MAX_PACKETS_PER_SECOND; i++) {
            assertTrue(limiter.tryAcquire(player), "packet " + i);
        }
        assertFalse(limiter.tryAcquire(player));

        clock.addAndGet(500 * MILLIS);
        assertFalse(limiter.tryAcquire(player), "window still holds 25 packets");

        clock.addAndGet(500 * MILLIS);
        for (int i = 0; i < ControlRateLimiter.MAX_PACKETS_PER_SECOND; i++) {
            assertTrue(limiter.tryAcquire(player), "window flushed at exactly 1 s");
        }
        assertFalse(limiter.tryAcquire(player));
    }

    @Test
    void logSlotIsThrottledToOnceEveryFiveSeconds() {
        AtomicLong clock = new AtomicLong(7 * SECOND);
        ControlRateLimiter limiter = new ControlRateLimiter(clock::get);
        UUID player = UUID.randomUUID();
        assertTrue(limiter.consumeLogSlot(player));
        assertFalse(limiter.consumeLogSlot(player));
        clock.addAndGet(LOG_INTERVAL - 1);
        assertFalse(limiter.consumeLogSlot(player));
        clock.addAndGet(1);
        assertTrue(limiter.consumeLogSlot(player));
    }

    @Test
    void playersAreIsolatedAndRemoveClearsState() {
        AtomicLong clock = new AtomicLong();
        ControlRateLimiter limiter = new ControlRateLimiter(clock::get);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        for (int i = 0; i < ControlRateLimiter.MAX_PACKETS_PER_SECOND; i++) {
            assertTrue(limiter.tryAcquire(first));
        }
        assertFalse(limiter.tryAcquire(first));
        assertTrue(limiter.tryAcquire(second));
        assertEquals(2, limiter.trackedPlayers());
        limiter.remove(first);
        assertEquals(1, limiter.trackedPlayers());
        assertTrue(limiter.tryAcquire(first));
    }
}