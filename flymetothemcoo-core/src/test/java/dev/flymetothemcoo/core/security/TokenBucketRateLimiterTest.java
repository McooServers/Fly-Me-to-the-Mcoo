package dev.flymetothemcoo.core.security;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class TokenBucketRateLimiterTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void guiDefaultsAllowBurstEightThenRefillFivePerSecond() {
        AtomicLong clock = new AtomicLong(10 * SECOND);
        TokenBucketRateLimiter limiter = TokenBucketRateLimiter.guiRequests(clock::get);
        UUID player = UUID.randomUUID();
        for (int i = 0; i < TokenBucketRateLimiter.GUI_REQUEST_CAPACITY; i++) {
            assertTrue(limiter.tryAcquire(player), "burst token " + i);
        }
        assertFalse(limiter.tryAcquire(player));

        clock.addAndGet(SECOND / 5);
        assertTrue(limiter.tryAcquire(player), "200 ms refills one token");
        assertFalse(limiter.tryAcquire(player), "only one token refilled");

        clock.addAndGet(SECOND);
        for (int i = 0; i < 5; i++) {
            assertTrue(limiter.tryAcquire(player));
        }
        assertFalse(limiter.tryAcquire(player));
    }

    @Test
    void tokensNeverExceedCapacityAfterLongIdle() {
        AtomicLong clock = new AtomicLong();
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(3, 1.0, clock::get);
        UUID player = UUID.randomUUID();
        clock.addAndGet(100 * SECOND);
        assertTrue(limiter.tryAcquire(player));
        assertEquals(2.0, limiter.availableTokens(player), 1.0E-9);
        clock.addAndGet(100 * SECOND);
        assertEquals(3.0, limiter.availableTokens(player), 1.0E-9);
    }

    @Test
    void playersAreIsolatedAndRemoveClearsState() {
        AtomicLong clock = new AtomicLong();
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(1, 0.5, clock::get);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        assertTrue(limiter.tryAcquire(first));
        assertFalse(limiter.tryAcquire(first));
        assertTrue(limiter.tryAcquire(second), "second player has its own bucket");
        assertEquals(2, limiter.trackedPlayers());
        limiter.remove(first);
        assertEquals(1, limiter.trackedPlayers());
        assertTrue(limiter.tryAcquire(first), "removal restores a full bucket");
    }

    @Test
    void backwardClockDoesNotCreateTokens() {
        AtomicLong clock = new AtomicLong(10 * SECOND);
        TokenBucketRateLimiter limiter = new TokenBucketRateLimiter(1, 1.0, clock::get);
        UUID player = UUID.randomUUID();
        assertTrue(limiter.tryAcquire(player));
        clock.set(0L);
        assertFalse(limiter.tryAcquire(player));
    }
}