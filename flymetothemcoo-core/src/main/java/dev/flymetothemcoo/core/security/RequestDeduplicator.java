package dev.flymetothemcoo.core.security;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Per-player sliding {@code requestId} replay window ({@code VEHICLE_PACK_SPEC.md} §6.7:
 * most recent 256 ids, 30 second TTL).
 *
 * <p>An empty or blank id is never recorded and is reported as {@link Decision#INVALID}; clients
 * must generate a fresh non-blank id for every GUI request (including {@code OPEN}).</p>
 */
public final class RequestDeduplicator {
    public static final int DEFAULT_MAX_RECENT = 256;
    public static final long DEFAULT_TTL_NANOS = 30_000_000_000L;

    public enum Decision {
        ACCEPTED,
        DUPLICATE,
        INVALID
    }

    private final int maxRecent;
    private final long ttlNanos;
    private final LongSupplier clock;
    private final Map<UUID, Window> windows = new ConcurrentHashMap<>();

    public RequestDeduplicator(int maxRecent, long ttlNanos, LongSupplier clock) {
        if (maxRecent <= 0) {
            throw new IllegalArgumentException("maxRecent must be positive");
        }
        if (ttlNanos <= 0L) {
            throw new IllegalArgumentException("ttlNanos must be positive");
        }
        this.maxRecent = maxRecent;
        this.ttlNanos = ttlNanos;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public static RequestDeduplicator defaults() {
        return new RequestDeduplicator(DEFAULT_MAX_RECENT, DEFAULT_TTL_NANOS, System::nanoTime);
    }

    public static RequestDeduplicator defaults(LongSupplier clock) {
        return new RequestDeduplicator(DEFAULT_MAX_RECENT, DEFAULT_TTL_NANOS, clock);
    }

    /**
     * Checks and records a request id in one atomic per-player step.
     */
    public Decision check(UUID playerId, String requestId) {
        Objects.requireNonNull(playerId, "playerId");
        if (requestId == null || requestId.isBlank()) {
            return Decision.INVALID;
        }
        long now = clock.getAsLong();
        Window window = windows.computeIfAbsent(playerId, ignored -> new Window());
        synchronized (window) {
            window.purgeExpired(now, ttlNanos);
            if (window.recent.containsKey(requestId)) {
                return Decision.DUPLICATE;
            }
            window.recent.put(requestId, now);
            while (window.recent.size() > maxRecent) {
                Iterator<String> iterator = window.recent.keySet().iterator();
                if (!iterator.hasNext()) {
                    break;
                }
                iterator.next();
                iterator.remove();
            }
            return Decision.ACCEPTED;
        }
    }

    public int recentIds(UUID playerId) {
        if (playerId == null) {
            return 0;
        }
        Window window = windows.get(playerId);
        if (window == null) {
            return 0;
        }
        synchronized (window) {
            window.purgeExpired(clock.getAsLong(), ttlNanos);
            return window.recent.size();
        }
    }

    public void remove(UUID playerId) {
        if (playerId != null) {
            windows.remove(playerId);
        }
    }

    public int trackedPlayers() {
        return windows.size();
    }

    private static final class Window {
        private final Map<String, Long> recent = new LinkedHashMap<>();

        private void purgeExpired(long nowNanos, long ttlNanos) {
            Iterator<Map.Entry<String, Long>> iterator = recent.entrySet().iterator();
            while (iterator.hasNext()) {
                Map.Entry<String, Long> entry = iterator.next();
                if (nowNanos - entry.getValue() >= ttlNanos) {
                    iterator.remove();
                } else {
                    // Insertion order is chronological; the first live entry stops the purge.
                    break;
                }
            }
        }
    }
}