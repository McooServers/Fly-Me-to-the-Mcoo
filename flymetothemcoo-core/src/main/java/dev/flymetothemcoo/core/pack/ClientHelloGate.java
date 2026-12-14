package dev.flymetothemcoo.core.pack;

/**
 * Per-connection {@code ClientHello} admission gate.
 *
 * <p>The first hello is always admitted so a cold join is never delayed. Once the server has sent
 * its Ack (and manifest attempt), duplicate hellos inside the cooldown window are rejected before
 * any definition/asset traversal. A disconnect removes the session; reconnect creates a fresh gate
 * whose first hello is admitted immediately.</p>
 *
 * <p>ClientHandshake retries at 1 Hz only while no Ack arrives; admitting one retry after the
 * window therefore preserves the normal handshake while a malicious client cannot force a manifest
 * rebuild per packet.</p>
 */
public final class ClientHelloGate {
    private final CooldownGate cooldown;
    private boolean handshakeCompleted;

    public ClientHelloGate(double cooldownSeconds) {
        this.cooldown = CooldownGate.ofSeconds(cooldownSeconds);
    }

    /**
     * Call before building any manifest.
     *
     * @return true when this hello should be processed
     */
    public synchronized boolean tryAcquire(long nowNanos) {
        if (!handshakeCompleted) {
            return true;
        }
        return cooldown.tryAcquire(nowNanos);
    }

    /** Marks that an Ack/manifest has been produced for this connection. */
    public synchronized void markHandshakeCompleted(long nowNanos) {
        handshakeCompleted = true;
        cooldown.tryAcquire(nowNanos);
    }

    public synchronized boolean handshakeCompleted() {
        return handshakeCompleted;
    }
}
