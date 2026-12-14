package dev.flymetothemcoo.core.pack;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** Per-player ClientHello admission: first/retry/reconnect behaviour. */
class ClientHelloGateTest {
    private static final long SECOND = 1_000_000_000L;

    @Test
    void firstHelloIsAlwaysAdmitted() {
        ClientHelloGate gate = new ClientHelloGate(5);
        assertTrue(gate.tryAcquire(100L));
        assertFalse(gate.handshakeCompleted());
    }

    @Test
    void duplicateHellosInsideWindowAreRejectedAfterHandshake() {
        ClientHelloGate gate = new ClientHelloGate(5);
        long now = 10 * SECOND;
        assertTrue(gate.tryAcquire(now));
        gate.markHandshakeCompleted(now);

        assertFalse(gate.tryAcquire(now + 1));
        assertFalse(gate.tryAcquire(now + SECOND));
        assertFalse(gate.tryAcquire(now + 4 * SECOND));
        assertFalse(gate.tryAcquire(now + 5 * SECOND - 1));
    }

    @Test
    void helloIsAdmittedAgainAfterCooldownWindow() {
        ClientHelloGate gate = new ClientHelloGate(5);
        long now = 10 * SECOND;
        gate.markHandshakeCompleted(now);

        assertTrue(gate.tryAcquire(now + 5 * SECOND));
        assertFalse(gate.tryAcquire(now + 5 * SECOND + 1));
    }

    @Test
    void reconnectWithFreshGateIsAdmittedImmediately() {
        ClientHelloGate oldConnection = new ClientHelloGate(5);
        long now = 10 * SECOND;
        oldConnection.markHandshakeCompleted(now);
        assertFalse(oldConnection.tryAcquire(now + SECOND));

        // PackSyncManager removes the session on disconnect; reconnect constructs a new gate.
        ClientHelloGate reconnected = new ClientHelloGate(5);
        assertTrue(reconnected.tryAcquire(now + SECOND));
    }

    @Test
    void retriesBeforeHandshakeCompletesAreNotDropped() {
        ClientHelloGate gate = new ClientHelloGate(5);
        long now = 10 * SECOND;
        assertTrue(gate.tryAcquire(now));
        assertTrue(gate.tryAcquire(now + SECOND),
                "a failed first attempt must be retryable before the handshake completes");
    }
}
