package dev.flymetothemcoo.core.security;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class RequestDeduplicatorTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void blankIdIsInvalidAndFreshIdIsAcceptedOnce() {
        AtomicLong clock = new AtomicLong();
        RequestDeduplicator dedup = RequestDeduplicator.defaults(clock::get);
        UUID player = UUID.randomUUID();
        assertEquals(RequestDeduplicator.Decision.INVALID, dedup.check(player, null));
        assertEquals(RequestDeduplicator.Decision.INVALID, dedup.check(player, ""));
        assertEquals(RequestDeduplicator.Decision.INVALID, dedup.check(player, "   "));
        assertEquals(RequestDeduplicator.Decision.ACCEPTED, dedup.check(player, "req-1"));
        assertEquals(RequestDeduplicator.Decision.DUPLICATE, dedup.check(player, "req-1"));
        assertEquals(RequestDeduplicator.Decision.ACCEPTED, dedup.check(player, "req-2"));
        assertEquals(2, dedup.recentIds(player));
    }

    @Test
    void replayWindowExpiresAfterThirtySeconds() {
        AtomicLong clock = new AtomicLong(5 * SECOND);
        RequestDeduplicator dedup = RequestDeduplicator.defaults(clock::get);
        UUID player = UUID.randomUUID();
        assertEquals(RequestDeduplicator.Decision.ACCEPTED, dedup.check(player, "req"));
        clock.addAndGet(RequestDeduplicator.DEFAULT_TTL_NANOS - 1);
        assertEquals(RequestDeduplicator.Decision.DUPLICATE, dedup.check(player, "req"));
        clock.addAndGet(1);
        assertEquals(RequestDeduplicator.Decision.ACCEPTED, dedup.check(player, "req"),
                "exactly 30 s old entries expire");
    }

    @Test
    void keepsAtMost256RecentIds() {
        AtomicLong clock = new AtomicLong();
        RequestDeduplicator dedup = RequestDeduplicator.defaults(clock::get);
        UUID player = UUID.randomUUID();
        for (int i = 0; i < RequestDeduplicator.DEFAULT_MAX_RECENT; i++) {
            assertEquals(RequestDeduplicator.Decision.ACCEPTED, dedup.check(player, "id-" + i));
        }
        assertEquals(RequestDeduplicator.Decision.DUPLICATE, dedup.check(player, "id-0"));
        assertEquals(RequestDeduplicator.Decision.ACCEPTED, dedup.check(player, "id-overflow"));
        assertEquals(RequestDeduplicator.DEFAULT_MAX_RECENT, dedup.recentIds(player));
        assertEquals(RequestDeduplicator.Decision.ACCEPTED, dedup.check(player, "id-0"),
                "oldest entry is evicted once the window is full");
    }

    @Test
    void playersAreIsolatedAndRemoveClearsWindow() {
        AtomicLong clock = new AtomicLong();
        RequestDeduplicator dedup = RequestDeduplicator.defaults(clock::get);
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        assertEquals(RequestDeduplicator.Decision.ACCEPTED, dedup.check(first, "same"));
        assertEquals(RequestDeduplicator.Decision.ACCEPTED, dedup.check(second, "same"));
        assertEquals(2, dedup.trackedPlayers());
        dedup.remove(first);
        assertEquals(0, dedup.recentIds(first));
        assertEquals(RequestDeduplicator.Decision.ACCEPTED, dedup.check(first, "same"));
    }
}