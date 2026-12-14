package dev.flymetothemcoo.core.runtime;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Process-local gate that lets the first failure for a key log a full stack trace.
 *
 * <p>Repeated failures for the same runtime instance (or the same scan/network item) are expected
 * after recovery attempts; they must not flood the log every tick. Callers log the full throwable
 * only when {@link #markReported(String)} returns {@code true} and fall back to a compact debug
 * line otherwise.</p>
 */
public final class FailureLogGate {
    private final Set<String> reported = ConcurrentHashMap.newKeySet();

    /** @return true only for the first report of a non-blank key */
    public boolean markReported(String key) {
        return key != null && !key.isBlank() && reported.add(key);
    }

    /** @return true only for the first report of a non-null UUID */
    public boolean markReported(UUID id) {
        return id != null && markReported(id.toString());
    }

    /** Number of distinct keys that have been reported. */
    public int size() {
        return reported.size();
    }
}