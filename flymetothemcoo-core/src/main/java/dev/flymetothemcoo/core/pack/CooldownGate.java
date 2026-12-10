package dev.flymetothemcoo.core.pack;

/**
 * Dependency-free monotonic cooldown gate used for manual sync requests
 * ({@code SyncRequestPayload <= 1 / 5 s}) and manifest re-send coalescing.
 */
public final class CooldownGate {
    private final long cooldownNanos;
    private long lastAcquiredNanos;
    private boolean acquiredOnce;

    public CooldownGate(long cooldownNanos) {
        if (cooldownNanos < 0L) {
            throw new IllegalArgumentException("cooldownNanos must be >= 0");
        }
        this.cooldownNanos = cooldownNanos;
    }

    public static CooldownGate ofSeconds(double seconds) {
        return new CooldownGate((long) (seconds * 1_000_000_000.0d));
    }

    public synchronized boolean tryAcquire(long nowNanos) {
        if (!acquiredOnce || nowNanos - lastAcquiredNanos >= cooldownNanos) {
            acquiredOnce = true;
            lastAcquiredNanos = nowNanos;
            return true;
        }
        return false;
    }

    public synchronized long remainingNanos(long nowNanos) {
        if (!acquiredOnce) {
            return 0L;
        }
        long remaining = cooldownNanos - (nowNanos - lastAcquiredNanos);
        return Math.max(0L, remaining);
    }

    public synchronized void reset() {
        acquiredOnce = false;
        lastAcquiredNanos = 0L;
    }
}