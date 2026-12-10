package dev.flymetothemcoo.core.security;

import java.util.ArrayDeque;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Per-player 1 second sliding-window limit for {@code ControlPayload} packets
 * ({@code VEHICLE_PACK_SPEC.md} §6.7: at most 25 packets per second).
 *
 * <p>Excess packets are dropped by the adapter. To avoid log flooding, the companion
 * {@link #consumeLogSlot(UUID)} permits one {@code event=net.rate_control} line per player every
 * 5 seconds.</p>
 */
public final class ControlRateLimiter {
    public static final int MAX_PACKETS_PER_SECOND = 25;
    public static final long WINDOW_NANOS = 1_000_000_000L;
    public static final long LOG_INTERVAL_NANOS = 5_000_000_000L;

    private final int maxPackets;
    private final long windowNanos;
    private final long logIntervalNanos;
    private final LongSupplier clock;
    private final Map<UUID, Window> windows = new ConcurrentHashMap<>();

    public ControlRateLimiter(LongSupplier clock) {
        this(MAX_PACKETS_PER_SECOND, WINDOW_NANOS, LOG_INTERVAL_NANOS, clock);
    }

    public ControlRateLimiter(int maxPackets, long windowNanos, long logIntervalNanos,
                              LongSupplier clock) {
        if (maxPackets <= 0) {
            throw new IllegalArgumentException("maxPackets must be positive");
        }
        if (windowNanos <= 0L || logIntervalNanos <= 0L) {
            throw new IllegalArgumentException("window/log intervals must be positive");
        }
        this.maxPackets = maxPackets;
        this.windowNanos = windowNanos;
        this.logIntervalNanos = logIntervalNanos;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Consumes a slot in the one-second window.
     *
     * @return true when the packet is within budget; false means it must be dropped
     */
    public boolean tryAcquire(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        long now = clock.getAsLong();
        Window window = windows.computeIfAbsent(playerId, ignored -> new Window());
        synchronized (window) {
            window.purge(now, windowNanos);
            if (window.recent.size() >= maxPackets) {
                return false;
            }
            window.recent.addLast(now);
            return true;
        }
    }

    /**
     * Reserves the throttled rate-limit log line for this player.
     *
     * @return true at most once per {@link #LOG_INTERVAL_NANOS}
     */
    public boolean consumeLogSlot(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        long now = clock.getAsLong();
        Window window = windows.computeIfAbsent(playerId, ignored -> new Window());
        synchronized (window) {
            if (window.lastLogNanos == Long.MIN_VALUE
                    || now - window.lastLogNanos >= logIntervalNanos) {
                window.lastLogNanos = now;
                return true;
            }
            return false;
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
        private final ArrayDeque<Long> recent = new ArrayDeque<>();
        private long lastLogNanos = Long.MIN_VALUE;

        private void purge(long nowNanos, long windowNanos) {
            while (!recent.isEmpty() && nowNanos - recent.peekFirst() >= windowNanos) {
                recent.removeFirst();
            }
        }
    }
}