package dev.flymetothemcoo.core.security;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Dependency-free per-player token bucket for {@code GuiRequestPayload} traffic
 * ({@code VEHICLE_PACK_SPEC.md} §6.7: capacity 8, refill 5/s).
 *
 * <p>The clock is injected as a monotonic nanosecond supplier so unit tests are deterministic and
 * do not sleep. Each player's bucket is synchronized individually; the map itself is concurrent.
 * Adapter code must call {@link #remove(UUID)} on disconnect to keep memory bounded.</p>
 */
public final class TokenBucketRateLimiter {
    public static final int GUI_REQUEST_CAPACITY = 8;
    public static final double GUI_REQUEST_REFILL_PER_SECOND = 5.0;

    private final double capacity;
    private final double refillPerNano;
    private final LongSupplier clock;
    private final Map<UUID, Bucket> buckets = new ConcurrentHashMap<>();

    public TokenBucketRateLimiter(int capacity, double refillPerSecond, LongSupplier clock) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive");
        }
        if (!Double.isFinite(refillPerSecond) || refillPerSecond < 0.0) {
            throw new IllegalArgumentException("refillPerSecond must be finite and >= 0");
        }
        this.capacity = capacity;
        this.refillPerNano = refillPerSecond / 1_000_000_000.0d;
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /** Spec defaults for {@code GuiRequestPayload}. */
    public static TokenBucketRateLimiter guiRequests() {
        return new TokenBucketRateLimiter(GUI_REQUEST_CAPACITY, GUI_REQUEST_REFILL_PER_SECOND,
                System::nanoTime);
    }

    public static TokenBucketRateLimiter guiRequests(LongSupplier clock) {
        return new TokenBucketRateLimiter(GUI_REQUEST_CAPACITY, GUI_REQUEST_REFILL_PER_SECOND, clock);
    }

    /**
     * Consumes one token for the player.
     *
     * @return true when the request is allowed
     */
    public boolean tryAcquire(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        long now = clock.getAsLong();
        Bucket bucket = buckets.computeIfAbsent(playerId, ignored -> new Bucket(capacity, now));
        synchronized (bucket) {
            bucket.refill(now, capacity, refillPerNano);
            if (bucket.tokens < 1.0d) {
                return false;
            }
            bucket.tokens -= 1.0d;
            return true;
        }
    }

    /**
     * @return tokens currently available (capped), useful for diagnostics/tests
     */
    public double availableTokens(UUID playerId) {
        Objects.requireNonNull(playerId, "playerId");
        Bucket bucket = buckets.get(playerId);
        if (bucket == null) {
            return capacity;
        }
        synchronized (bucket) {
            bucket.refill(clock.getAsLong(), capacity, refillPerNano);
            return bucket.tokens;
        }
    }

    public void remove(UUID playerId) {
        if (playerId != null) {
            buckets.remove(playerId);
        }
    }

    public int trackedPlayers() {
        return buckets.size();
    }

    private static final class Bucket {
        private double tokens;
        private long lastNanos;

        private Bucket(double tokens, long nowNanos) {
            this.tokens = tokens;
            this.lastNanos = nowNanos;
        }

        private void refill(long nowNanos, double capacity, double refillPerNano) {
            if (nowNanos > lastNanos) {
                tokens = Math.min(capacity, tokens + (nowNanos - lastNanos) * refillPerNano);
                lastNanos = nowNanos;
            }
        }
    }
}